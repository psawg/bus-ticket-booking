package com.sgu.busticket.event;

import com.sgu.busticket.event.TicketEmailEvents.TicketCancelledEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketRefundedEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketsPaidEvent;
import com.sgu.busticket.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Lắng nghe sự kiện vé sau khi transaction DB đã commit thành công và gửi email trên thread bất đồng bộ riêng,
 * bảo đảm không làm chậm giao dịch chính và cô lập hoàn toàn mọi lỗi từ dịch vụ email.
 */
@Component
public class TicketEmailListener {

    private static final Logger log = LoggerFactory.getLogger(TicketEmailListener.class);

    private final EmailService emailService;

    public TicketEmailListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @Async("emailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketsPaid(TicketsPaidEvent event) {
        try {
            emailService.sendBookingConfirmation(event.recipientEmail(), event.paymentRef(), event.tickets());
        } catch (Exception ex) {
            log.error("Không thể xử lý sự kiện email đặt vé {}: {}", event.paymentRef(), ex.getMessage());
        }
    }

    @Async("emailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketCancelled(TicketCancelledEvent event) {
        try {
            emailService.sendCancellationNotice(event.recipientEmail(), event.ticket());
        } catch (Exception ex) {
            log.error("Không thể xử lý sự kiện email hủy vé {}: {}", event.ticket().ticketCode(), ex.getMessage());
        }
    }

    @Async("emailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketRefunded(TicketRefundedEvent event) {
        try {
            emailService.sendRefundConfirmation(event.recipientEmail(), event.ticket());
        } catch (Exception ex) {
            log.error("Không thể xử lý sự kiện email hoàn tiền vé {}: {}", event.ticket().ticketCode(), ex.getMessage());
        }
    }
}
