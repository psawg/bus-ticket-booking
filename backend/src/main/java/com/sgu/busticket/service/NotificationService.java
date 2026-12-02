package com.sgu.busticket.service;

import com.sgu.busticket.entity.Notification;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.NotificationRepository;
import com.sgu.busticket.repository.TicketRepository;
import com.sgu.busticket.repository.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationService {

    public record NotificationPage(List<Notification> items, long unreadCount) {
    }

    private final NotificationRepository notificationRepository;
    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, TicketRepository ticketRepository,
                                UserRepository userRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public NotificationPage forUser(Long userId) {
        return new NotificationPage(notificationRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId),
                notificationRepository.countByUserIdAndReadFalse(userId));
    }

    @Transactional
    public Notification markRead(Long id, Long userId) {
        Notification notification = notificationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thông báo!"));
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    @Transactional
    public boolean markAllRead(Long userId) {
        notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).forEach(n -> n.setRead(true));
        return true;
    }

    @Transactional
    public void createIfAbsent(Long userId, String type, String title, String message, String link, String dedupKey) {
        if (userId == null || notificationRepository.findByDedupKey(dedupKey).isPresent()) return;
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return;
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setLink(link);
        notification.setDedupKey(dedupKey);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    @Transactional
    public void notifyPaid(Ticket ticket) {
        if (ticket.getUser() == null) return;
        String route = route(ticket);
        createIfAbsent(ticket.getUser().getId(), "BOOKING", "Đặt vé thành công",
                "Vé " + ticket.getTicketCode() + " cho chuyến " + route + " đã được thanh toán.",
                "my-tickets.html", "paid:" + ticket.getId());
    }

    @Transactional
    public void notifyCancelled(Ticket ticket) {
        if (ticket.getUser() == null) return;
        createIfAbsent(ticket.getUser().getId(), "CANCELLATION", "Vé đã được hủy",
                "Vé " + ticket.getTicketCode() + " đã được hủy. Kiểm tra thông tin hoàn tiền trong Vé của tôi.",
                "my-tickets.html", "cancelled:" + ticket.getId() + ":" + ticket.getCancelledAt());
    }

    @Transactional
    public void notifyRefunded(Ticket ticket) {
        if (ticket.getUser() == null) return;
        createIfAbsent(ticket.getUser().getId(), "REFUND", "Hoàn tiền đã được xác nhận",
                "Yêu cầu hoàn tiền của vé " + ticket.getTicketCode() + " đã được xác nhận.",
                "my-tickets.html", "refunded:" + ticket.getId() + ":" + ticket.getRefundedAt());
    }

    @Scheduled(fixedRate = 900000)
    @Transactional
    public void createTripReminders() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Ticket> tickets = ticketRepository.findByPaymentStatusAndStatusInAndTrip_DepartureTimeBetween(
                "PAID", List.of("BOOKED"), now.plusHours(23), now.plusHours(25));
        for (Ticket ticket : tickets) {
            if (ticket.getUser() == null) continue;
            createIfAbsent(ticket.getUser().getId(), "TRIP_REMINDER", "Nhắc lịch khởi hành",
                    "Chuyến " + route(ticket) + " của vé " + ticket.getTicketCode() + " sẽ khởi hành trong khoảng 24 giờ tới.",
                    "my-tickets.html", "reminder:" + ticket.getId() + ":" + ticket.getTrip().getDepartureTime().toLocalDate());
        }
    }

    private String route(Ticket ticket) {
        if (ticket.getTrip() == null || ticket.getTrip().getRoute() == null) return "—";
        return ticket.getTrip().getRoute().getDeparture() + " → " + ticket.getTrip().getRoute().getDestination();
    }
}
