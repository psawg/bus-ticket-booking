package com.sgu.busticket.event;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.repository.TicketRepository;
import com.sgu.busticket.service.NotificationService;
import com.sgu.busticket.event.TicketEmailEvents.TicketCancelledEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketRefundedEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketsPaidEvent;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Component
public class NotificationListener {

    private final TicketRepository ticketRepository;
    private final NotificationService notificationService;

    public NotificationListener(TicketRepository ticketRepository, NotificationService notificationService) {
        this.ticketRepository = ticketRepository;
        this.notificationService = notificationService;
    }

    @Async("emailTaskExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketsPaid(TicketsPaidEvent event) {
        event.tickets().forEach(snapshot -> ticketRepository.findById(snapshot.ticketId())
                .ifPresent(notificationService::notifyPaid));
    }

    @Async("emailTaskExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketCancelled(TicketCancelledEvent event) {
        find(event.ticket().ticketId()).ifPresent(notificationService::notifyCancelled);
    }

    @Async("emailTaskExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketRefunded(TicketRefundedEvent event) {
        find(event.ticket().ticketId()).ifPresent(notificationService::notifyRefunded);
    }

    private java.util.Optional<Ticket> find(Long id) {
        return id == null ? java.util.Optional.empty() : ticketRepository.findById(id);
    }
}
