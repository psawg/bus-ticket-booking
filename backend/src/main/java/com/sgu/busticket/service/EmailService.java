package com.sgu.busticket.service;

import com.sgu.busticket.event.TicketEmailEvents.TicketEmailSnapshot;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final long RESEND_COOLDOWN_SECONDS = 60L;

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final QrCodeService qrCodeService;
    private final EmailTemplateBuilder templateBuilder;
    private final Clock clock;
    private final boolean mailEnabled;
    private final String mailFrom;
    private final Map<Long, Instant> lastResendByTicketId = new ConcurrentHashMap<>();

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        QrCodeService qrCodeService,
                        EmailTemplateBuilder templateBuilder,
                        Clock clock,
                        @Value("${app.mail.enabled:false}") boolean mailEnabled,
                        @Value("${app.mail.from:no-reply@sgubusticket.local}") String mailFrom) {
        this.mailSenderProvider = mailSenderProvider;
        this.qrCodeService = qrCodeService;
        this.templateBuilder = templateBuilder;
        this.clock = clock;
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
    }

    public boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    /**
     * Kiểm tra và ghi nhận mốc chống gửi lặp 60 giây cho thao tác Gửi lại email vé (FR-020).
     */
    public void checkAndRecordResendCooldown(Long ticketId) {
        Instant now = clock.instant();
        Instant last = lastResendByTicketId.get(ticketId);
        if (last != null) {
            long elapsed = Duration.between(last, now).getSeconds();
            if (elapsed >= 0 && elapsed < RESEND_COOLDOWN_SECONDS) {
                long remaining = RESEND_COOLDOWN_SECONDS - elapsed;
                throw new IllegalStateException(
                        "Bạn vừa gửi lại email cho vé này. Vui lòng đợi " + remaining + " giây trước khi gửi lại!");
            }
        }
        lastResendByTicketId.put(ticketId, now);
    }

    public void sendBookingConfirmation(String recipientEmail, String paymentRef, List<TicketEmailSnapshot> tickets) {
        if (tickets == null || tickets.isEmpty()) {
            return;
        }
        if (!canDispatch(recipientEmail, "đặt vé " + paymentRef)) {
            return;
        }
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender == null) {
                log.warn("Không tìm thấy JavaMailSender khả dụng, bỏ qua gửi email đặt vé {}", paymentRef);
                return;
            }
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, StandardCharsets.UTF_8.name());
            helper.setFrom(resolveFrom());
            helper.setTo(recipientEmail.trim());
            helper.setSubject(templateBuilder.buildBookingSubject(tickets));
            helper.setText(templateBuilder.buildBookingConfirmationHtml(paymentRef, tickets), true);

            for (int i = 0; i < tickets.size(); i++) {
                TicketEmailSnapshot tk = tickets.get(i);
                byte[] qrBytes = qrCodeService.generatePngBytes(
                        qrCodeService.formatQrPayload(tk.ticketCode()), QrCodeService.DEFAULT_QR_SIZE);
                helper.addInline(EmailTemplateBuilder.cidForIndex(i), new ByteArrayResource(qrBytes), "image/png");
            }

            sender.send(message);
            log.info("Đã gửi email vé điện tử ({} vé) tới {}", tickets.size(), recipientEmail.trim());
        } catch (Exception ex) {
            log.error("Lỗi gửi email xác nhận đặt vé {} tới {}: {}", paymentRef, recipientEmail, ex.getMessage());
        }
    }

    public void sendCancellationNotice(String recipientEmail, TicketEmailSnapshot ticket) {
        if (ticket == null || !canDispatch(recipientEmail, "hủy vé " + ticket.ticketCode())) {
            return;
        }
        sendHtmlEmail(
                recipientEmail,
                templateBuilder.buildCancellationSubject(ticket),
                templateBuilder.buildCancellationHtml(ticket),
                "hủy vé " + ticket.ticketCode()
        );
    }

    public void sendRefundConfirmation(String recipientEmail, TicketEmailSnapshot ticket) {
        if (ticket == null || !canDispatch(recipientEmail, "hoàn tiền vé " + ticket.ticketCode())) {
            return;
        }
        sendHtmlEmail(
                recipientEmail,
                templateBuilder.buildRefundSubject(ticket),
                templateBuilder.buildRefundConfirmedHtml(ticket),
                "hoàn tiền vé " + ticket.ticketCode()
        );
    }

    private void sendHtmlEmail(String recipientEmail, String subject, String html, String contextLabel) {
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender == null) {
                log.warn("Không tìm thấy JavaMailSender khả dụng, bỏ qua gửi email {}", contextLabel);
                return;
            }
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, StandardCharsets.UTF_8.name());
            helper.setFrom(resolveFrom());
            helper.setTo(recipientEmail.trim());
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
            log.info("Đã gửi email {} tới {}", contextLabel, recipientEmail.trim());
        } catch (Exception ex) {
            log.error("Lỗi gửi email {} tới {}: {}", contextLabel, recipientEmail, ex.getMessage());
        }
    }

    private boolean canDispatch(String recipientEmail, String contextLabel) {
        if (!isValidEmail(recipientEmail)) {
            log.debug("Bỏ qua gửi email {} vì địa chỉ email trống hoặc không hợp lệ.", contextLabel);
            return false;
        }
        if (!mailEnabled) {
            log.info("[MAIL_DISABLED] Bỏ qua gửi email thật cho {} tới {} (app.mail.enabled=false).",
                    contextLabel, recipientEmail.trim());
            return false;
        }
        return true;
    }

    private String resolveFrom() {
        return (mailFrom != null && !mailFrom.isBlank()) ? mailFrom.trim() : "no-reply@sgubusticket.local";
    }
}
