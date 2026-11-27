package com.sgu.busticket.service;

import com.sgu.busticket.event.TicketEmailEvents.TicketEmailSnapshot;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EmailServiceTest {

    private JavaMailSender mailSender;
    private QrCodeService qrCodeService;
    private EmailTemplateBuilder templateBuilder;
    private AtomicReference<Instant> currentInstant;
    private Clock mutableClock;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        qrCodeService = new QrCodeService();
        templateBuilder = new EmailTemplateBuilder();
        currentInstant = new AtomicReference<>(Instant.parse("2026-11-28T03:00:00Z"));
        mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("Asia/Ho_Chi_Minh");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        when(mailSender.createMimeMessage())
                .thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @SuppressWarnings("unchecked")
    private EmailService createService(boolean mailEnabled) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);
        return new EmailService(provider, qrCodeService, templateBuilder, mutableClock, mailEnabled, "sgu-bus@test.local");
    }

    @Test
    void sendBookingConfirmation_consolidatesMultipleSeatsIntoOneEmailWithInlineQrImages() throws Exception {
        EmailService service = createService(true);
        List<TicketEmailSnapshot> tickets = List.of(
                snapshot(1L, "SGU-A11111", "A01", "Nguyễn <script>An</script>", new BigDecimal("250000"), null, null, null, null),
                snapshot(2L, "SGU-B22222", "A02", "Nguyễn <script>An</script>", new BigDecimal("250000"), null, null, null, null)
        );

        service.sendBookingConfirmation("khach@example.com", "PAY-MULTI01", tickets);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());

        MimeMessage sent = captor.getValue();
        assertThat(sent.getSubject()).contains("2 vé điện tử");
        assertThat(sent.getAllRecipients()[0].toString()).isEqualTo("khach@example.com");

        List<String> htmlParts = new ArrayList<>();
        List<String> contentIds = new ArrayList<>();
        collectMultipartInfo(sent.getContent(), htmlParts, contentIds);

        String html = String.join("\n", htmlParts);
        assertThat(html).contains("SGU-A11111", "SGU-B22222", "cid:qrCode", "cid:qrCode-2");
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;An&lt;/script&gt;");
        assertThat(contentIds).contains("<qrCode>", "<qrCode-2>");
    }

    @Test
    void sendCancellationNotice_includesRefundInfoForPaidAndZeroForPending() throws Exception {
        EmailService service = createService(true);
        TicketEmailSnapshot paidCancelled = snapshot(
                3L, "SGU-CAN001", "B01", "Trần Bình", new BigDecimal("300000"),
                "Đổi lịch công tác", new BigDecimal("210000"), "Vietcombank · 0123456789 · TRAN BINH", null
        );
        TicketEmailSnapshot pendingCancelled = snapshot(
                4L, "SGU-CAN002", "B02", "Trần Bình", new BigDecimal("300000"),
                "Hủy đơn chưa thanh toán", BigDecimal.ZERO, null, null
        );

        service.sendCancellationNotice("khach@example.com", paidCancelled);
        service.sendCancellationNotice("khach@example.com", pendingCancelled);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(captor.capture());

        List<String> html1 = new ArrayList<>();
        collectMultipartInfo(captor.getAllValues().get(0).getContent(), html1, new ArrayList<>());
        assertThat(String.join("\n", html1))
                .contains("SGU-CAN001", "Đổi lịch công tác", "210,000 đ", "Vietcombank · 0123456789 · TRAN BINH");

        List<String> html2 = new ArrayList<>();
        collectMultipartInfo(captor.getAllValues().get(1).getContent(), html2, new ArrayList<>());
        assertThat(String.join("\n", html2))
                .contains("SGU-CAN002", "0 đ");
    }

    @Test
    void sendRefundConfirmation_sendsAmountTimestampAndNote() throws Exception {
        EmailService service = createService(true);
        TicketEmailSnapshot refunded = new TicketEmailSnapshot(
                5L, "SGU-REF001", "Lê Cường", "0909123456",
                "TP. Hồ Chí Minh ➔ Đà Lạt", LocalDateTime.of(2026, 12, 1, 8, 0),
                "Limousine 34 chỗ", "51B-999.99", "A05",
                new BigDecimal("250000"), "REFUNDED", "Đổi kế hoạch",
                new BigDecimal("250000"), "MB Bank · 987654321 · LE CUONG",
                LocalDateTime.of(2026, 11, 28, 10, 30), "FT261128999999"
        );

        service.sendRefundConfirmation("cuong@example.com", refunded);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(captor.capture());

        List<String> htmlParts = new ArrayList<>();
        collectMultipartInfo(captor.getValue().getContent(), htmlParts, new ArrayList<>());
        assertThat(String.join("\n", htmlParts))
                .contains("SGU-REF001", "250,000 đ", "10:30 - 28/11/2026", "FT261128999999");
    }

    @Test
    void smtpFailure_isIsolatedAndNeverThrowsToCaller() {
        EmailService service = createService(true);
        doThrow(new MailSendException("SMTP timeout simulated")).when(mailSender).send(any(MimeMessage.class));

        TicketEmailSnapshot tk = snapshot(6L, "SGU-ERR001", "A06", "Khách Test",
                new BigDecimal("200000"), "Hủy thử", new BigDecimal("200000"), "ACB · 111222333 · TEST", null);

        assertThatCode(() -> service.sendBookingConfirmation("ok@example.com", "PAY-ERR", List.of(tk)))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.sendCancellationNotice("ok@example.com", tk))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.sendRefundConfirmation("ok@example.com", tk))
                .doesNotThrowAnyException();
    }

    @Test
    void disabledFlagOrInvalidEmail_neverInvokesMailSender() {
        EmailService disabledService = createService(false);
        TicketEmailSnapshot tk = snapshot(7L, "SGU-OFF001", "A07", "Khách Test",
                new BigDecimal("200000"), null, null, null, null);

        disabledService.sendBookingConfirmation("ok@example.com", "PAY-OFF", List.of(tk));
        disabledService.sendCancellationNotice("ok@example.com", tk);
        disabledService.sendRefundConfirmation("ok@example.com", tk);
        verifyNoInteractions(mailSender);

        EmailService enabledService = createService(true);
        enabledService.sendBookingConfirmation("", "PAY-EMPTY", List.of(tk));
        enabledService.sendBookingConfirmation("not-an-email", "PAY-BAD", List.of(tk));
        verifyNoInteractions(mailSender);
    }

    @Test
    void resendCooldown_blocksRepeatWithin60SecondsAndAllowsAfter() {
        EmailService service = createService(true);

        assertThatCode(() -> service.checkAndRecordResendCooldown(100L)).doesNotThrowAnyException();

        currentInstant.set(currentInstant.get().plusSeconds(30));
        assertThatThrownBy(() -> service.checkAndRecordResendCooldown(100L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("30 giây");

        currentInstant.set(currentInstant.get().plusSeconds(31));
        assertThatCode(() -> service.checkAndRecordResendCooldown(100L)).doesNotThrowAnyException();
    }

    private TicketEmailSnapshot snapshot(Long id, String code, String seat, String name,
                                         BigDecimal price, String cancelReason, BigDecimal refundAmount,
                                         String bankSummary, String refundNote) {
        return new TicketEmailSnapshot(
                id, code, name, "0909123456",
                "TP. Hồ Chí Minh ➔ Đà Lạt", LocalDateTime.of(2026, 12, 1, 8, 0),
                "Xe Test", "51B-123.45", seat, price, "PAID",
                cancelReason, refundAmount, bankSummary, null, refundNote
        );
    }

    private void collectMultipartInfo(Object content, List<String> htmlParts, List<String> contentIds) throws Exception {
        if (content instanceof String s) {
            htmlParts.add(s);
            return;
        }
        if (content instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart part = mp.getBodyPart(i);
                String[] cids = part.getHeader("Content-ID");
                if (cids != null) {
                    contentIds.addAll(List.of(cids));
                }
                collectMultipartInfo(part.getContent(), htmlParts, contentIds);
            }
        }
    }
}
