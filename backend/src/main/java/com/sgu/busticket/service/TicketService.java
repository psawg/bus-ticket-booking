package com.sgu.busticket.service;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.TicketRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;

    public TicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    public List<Ticket> getAllTickets() {
        return ticketRepository.findAllByOrderByBookingTimeDesc();
    }

    public List<Ticket> getTicketsByTripId(Long tripId) {
        return ticketRepository.findByTripIdOrderBySeatNumberAsc(tripId);
    }

    public List<Ticket> getTicketsByUserId(Long userId) {
        return ticketRepository.findByUserIdOrderByBookingTimeDesc(userId);
    }

    public List<Ticket> getTicketsByPaymentRef(String paymentRef) {
        return ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
    }

    public Optional<Ticket> getTicketByCode(String ticketCode) {
        return ticketRepository.findByTicketCodeIgnoreCase(ticketCode.trim());
    }

    public long countBookedSeats(Long tripId) {
        return ticketRepository.countByTripIdAndStatusNot(tripId, "CANCELLED");
    }

    public Map<Long, List<Ticket>> getTicketsGroupedByTripIds(Collection<Long> tripIds) {
        if (tripIds == null || tripIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return ticketRepository.findByTripIdInOrderBySeatNumberAsc(tripIds).stream()
                .collect(Collectors.groupingBy(t -> t.getTrip().getId()));
    }

    public Set<String> getBookedSeatNumbers(Long tripId) {
        return ticketRepository.findByTripIdOrderBySeatNumberAsc(tripId).stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                .map(Ticket::getSeatNumber)
                .collect(Collectors.toSet());
    }

    public Map<String, List<String>> generateSeatLayout(int totalSeats) {
        int capacity = (totalSeats > 0) ? totalSeats : 40;
        int half = (int) Math.ceil(capacity / 2.0);

        List<String> rowA = new ArrayList<>();
        for (int i = 1; i <= half; i++) {
            rowA.add(String.format("A%02d", i));
        }

        List<String> rowB = new ArrayList<>();
        for (int i = 1; i <= (capacity - half); i++) {
            rowB.add(String.format("B%02d", i));
        }

        Map<String, List<String>> layout = new LinkedHashMap<>();
        layout.put("rowA", rowA);
        layout.put("rowB", rowB);
        return layout;
    }

    // 1. Đặt vé ONLINE: Khóa giữ ghế trong 10 phút ở trạng thái PENDING_PAYMENT
    @Transactional
    public List<Ticket> bookSeatsOnline(Trip trip, User user, String passengerName,
                                        String passengerPhone, String passengerEmail,
                                        List<String> selectedSeats) {
        if (selectedSeats == null || selectedSeats.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế trên sơ đồ!");
        }

        String paymentRef = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusMinutes(10);

        List<Ticket> createdTickets = new ArrayList<>();
        for (String seat : selectedSeats) {
            String cleanSeat = seat.trim().toUpperCase();
            if (ticketRepository.existsByTripIdAndSeatNumberAndStatusNot(trip.getId(), cleanSeat, "CANCELLED")) {
                throw new IllegalStateException("Ghế " + cleanSeat + " vừa có hành khách khác chọn/đặt. Vui lòng chọn ghế khác!");
            }

            Ticket ticket = new Ticket();
            ticket.setTicketCode("SGU-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            ticket.setUser(user);
            ticket.setTrip(trip);
            ticket.setPassengerName(passengerName.trim());
            ticket.setPassengerPhone(passengerPhone.trim());
            ticket.setPassengerEmail(passengerEmail != null ? passengerEmail.trim() : null);
            ticket.setSeatNumber(cleanSeat);
            ticket.setTotalPrice(trip.getPrice());
            ticket.setStatus("PENDING_PAYMENT");
            ticket.setBookingTime(now);
            ticket.setBookingChannel("ONLINE");
            ticket.setPaymentMethod("QR_BANK");
            ticket.setPaymentStatus("PENDING");
            ticket.setPaymentRef(paymentRef);
            ticket.setPaymentExpiresAt(expiresAt);

            createdTickets.add(saveWithSeatLockGuard(ticket, cleanSeat));
        }
        return createdTickets;
    }

    // 2. Xác nhận thanh toán Online thành công -> chuyển sang BOOKED & PAID
    @Transactional
    public List<Ticket> confirmOnlinePayment(String paymentRef, String paymentMethod) {
        List<Ticket> tickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
        if (tickets.isEmpty()) {
            throw new IllegalArgumentException("Không tìm thấy đơn thanh toán " + paymentRef);
        }

        LocalDateTime now = LocalDateTime.now();
        for (Ticket tk : tickets) {
            if ("CANCELLED".equalsIgnoreCase(tk.getStatus())) {
                throw new IllegalStateException("Đơn thanh toán này đã bị hủy hoặc hết thời gian giữ ghế!");
            }
            if (tk.getPaymentExpiresAt() != null && now.isAfter(tk.getPaymentExpiresAt())
                    && "PENDING_PAYMENT".equalsIgnoreCase(tk.getStatus())) {
                releaseTicketsAsExpired(tickets, now);
                throw new IllegalStateException("Đơn thanh toán đã quá 10 phút giữ ghế. Vui lòng đặt lại!");
            }
        }

        String method = (paymentMethod != null && !paymentMethod.isBlank()) ? paymentMethod.trim().toUpperCase() : "QR_BANK";
        for (Ticket tk : tickets) {
            if ("PENDING_PAYMENT".equalsIgnoreCase(tk.getStatus())) {
                tk.setStatus("BOOKED");
                tk.setPaymentStatus("PAID");
                tk.setPaymentMethod(method);
                tk.setPaidAt(now);
                ticketRepository.save(tk);
            }
        }
        return tickets;
    }

    // 3. Khách chủ động hủy đơn đang chờ thanh toán để nhả ghế ngay
    @Transactional
    public void cancelPendingPayment(String paymentRef) {
        List<Ticket> tickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
        LocalDateTime now = LocalDateTime.now();
        for (Ticket tk : tickets) {
            if ("PENDING_PAYMENT".equalsIgnoreCase(tk.getStatus())) {
                tk.setStatus("CANCELLED");
                tk.setPaymentStatus("EXPIRED");
                tk.setCancelReason("Khách hủy giao dịch trước khi thanh toán");
                tk.setCancelledAt(now);
                ticketRepository.save(tk);
            }
        }
    }

    // 4. Bán vé OFFLINE tại quầy (Nhân viên thu tiền trực tiếp -> PAID & BOOKED ngay)
    @Transactional
    public List<Ticket> bookSeatsOffline(Trip trip, String passengerName, String passengerPhone,
                                         String passengerEmail, List<String> selectedSeats,
                                         String paymentMethod) {
        if (selectedSeats == null || selectedSeats.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế trên sơ đồ!");
        }

        String paymentRef = "POS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        String method = (paymentMethod != null && !paymentMethod.isBlank()) ? paymentMethod.trim().toUpperCase() : "CASH";

        List<Ticket> createdTickets = new ArrayList<>();
        for (String seat : selectedSeats) {
            String cleanSeat = seat.trim().toUpperCase();
            if (ticketRepository.existsByTripIdAndSeatNumberAndStatusNot(trip.getId(), cleanSeat, "CANCELLED")) {
                throw new IllegalStateException("Ghế " + cleanSeat + " đã có người đặt. Vui lòng chọn ghế khác!");
            }

            Ticket ticket = new Ticket();
            ticket.setTicketCode("SGU-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            ticket.setTrip(trip);
            ticket.setPassengerName(passengerName.trim());
            ticket.setPassengerPhone(passengerPhone.trim());
            ticket.setPassengerEmail(passengerEmail != null ? passengerEmail.trim() : null);
            ticket.setSeatNumber(cleanSeat);
            ticket.setTotalPrice(trip.getPrice());
            ticket.setStatus("BOOKED");
            ticket.setBookingTime(now);
            ticket.setBookingChannel("OFFLINE");
            ticket.setPaymentMethod(method);
            ticket.setPaymentStatus("PAID");
            ticket.setPaymentRef(paymentRef);
            ticket.setPaidAt(now);

            createdTickets.add(saveWithSeatLockGuard(ticket, cleanSeat));
        }
        return createdTickets;
    }

    // Lưu vé và chặn đặt trùng ghế ở tầng DB (seat_lock_key unique) phòng trường hợp
    // 2 request đặt cùng ghế lọt qua được bước kiểm tra existsByTripIdAndSeatNumberAndStatusNot ở trên gần như đồng thời
    private Ticket saveWithSeatLockGuard(Ticket ticket, String seatCode) {
        try {
            return ticketRepository.saveAndFlush(ticket);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Ghế " + seatCode + " vừa có hành khách khác đặt. Vui lòng chọn ghế khác!");
        }
    }

    // 5. Tự động quét mỗi 60 giây để nhả ghế cho các đơn quá hạn 10 phút
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void releaseExpiredPendingTickets() {
        LocalDateTime now = LocalDateTime.now();
        List<Ticket> expired = ticketRepository.findByStatusAndPaymentExpiresAtBefore("PENDING_PAYMENT", now);
        if (!expired.isEmpty()) {
            releaseTicketsAsExpired(expired, now);
        }
    }

    private void releaseTicketsAsExpired(List<Ticket> tickets, LocalDateTime now) {
        for (Ticket tk : tickets) {
            tk.setStatus("CANCELLED");
            tk.setPaymentStatus("EXPIRED");
            tk.setCancelReason("Hết thời gian giữ ghế (10 phút)");
            tk.setCancelledAt(now);
            ticketRepository.save(tk);
        }
    }

    // Trả về vé đã hủy nếu hợp lệ, null nếu không hủy được (vé không thuộc về khách, hoặc đã check-in/hủy từ trước)
    public Ticket cancelTicketByCustomer(Long ticketId, Long userId) {
        Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
        if (ticket != null
                && ticket.getUser() != null
                && ticket.getUser().getId().equals(userId)
                && ("BOOKED".equalsIgnoreCase(ticket.getStatus()) || "PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus()))) {
            markCancelled(ticket, "Khách hàng chủ động hủy vé");
            return ticketRepository.save(ticket);
        }
        return null;
    }

    // Hủy vé = nhả ghế ngay lập tức, không cần ai duyệt trước.
    // Nếu vé đã thanh toán (PAID) thì chuyển khoản tiền sang "chờ hoàn tiền" (REFUND_PENDING) -
    // việc hủy ghế và việc hoàn tiền là 2 bước tách biệt, vì hệ thống VNPay giả lập không có API tự hoàn tiền,
    // nhân viên/admin phải xác nhận đã chuyển khoản lại cho khách (xem confirmRefund).
    private void markCancelled(Ticket ticket, String reason) {
        ticket.setStatus("CANCELLED");
        ticket.setCancelReason(reason);
        ticket.setCancelledAt(LocalDateTime.now());
        if ("PAID".equalsIgnoreCase(ticket.getPaymentStatus())) {
            ticket.setPaymentStatus("REFUND_PENDING");
            ticket.setRefundAmount(ticket.getTotalPrice());
        }
    }

    // Nhân viên/Admin xác nhận đã hoàn tiền thủ công cho khách (chuyển khoản/tiền mặt ngoài hệ thống)
    public Ticket confirmRefund(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));
        if (!"REFUND_PENDING".equalsIgnoreCase(ticket.getPaymentStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " không ở trạng thái chờ hoàn tiền!");
        }
        ticket.setPaymentStatus("REFUNDED");
        return ticketRepository.save(ticket);
    }

    public List<Ticket> searchTickets(String keyword, String status) {
        List<Ticket> results;
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            results = ticketRepository
                    .findByTicketCodeContainingIgnoreCaseOrPassengerPhoneContainingOrPassengerNameContainingIgnoreCase(kw, kw, kw);
        } else {
            results = ticketRepository.findAllByOrderByBookingTimeDesc();
        }

        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status)) {
            results = results.stream()
                    .filter(t -> status.equalsIgnoreCase(t.getStatus()))
                    .collect(Collectors.toList());
        }
        return results;
    }

    public Ticket checkInTicket(Long ticketId, String staffName) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));
        if ("PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus()) || "PENDING".equalsIgnoreCase(ticket.getPaymentStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " chưa thanh toán, không thể check-in!");
        }
        if ("BOOKED".equalsIgnoreCase(ticket.getStatus())) {
            ticket.setStatus("CHECKED_IN");
            ticket.setCheckedInBy(staffName);
            return ticketRepository.save(ticket);
        }
        return ticket;
    }

    public Ticket cancelTicket(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));
        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã check-in (khách đã lên xe), không thể hủy!");
        }
        if (!"CANCELLED".equalsIgnoreCase(ticket.getStatus())) {
            markCancelled(ticket, "Nhân viên/Admin hủy vé");
            return ticketRepository.save(ticket);
        }
        return ticket;
    }

    public void saveTicket(Ticket ticket) {
        ticketRepository.save(ticket);
    }
}