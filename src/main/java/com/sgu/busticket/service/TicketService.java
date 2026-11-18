package com.sgu.busticket.service;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;

    private final java.util.concurrent.ConcurrentHashMap<Long, Object> tripLocks = new java.util.concurrent.ConcurrentHashMap<>();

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

    public long countBookedSeats(Long tripId) {
        return ticketRepository.countByTripIdAndStatusNot(tripId, "CANCELLED");
    }

    // Lấy tập hợp mã ghế đã có người đặt (không tính vé đã hủy)
    public Set<String> getBookedSeatNumbers(Long tripId) {
        return ticketRepository.findByTripIdOrderBySeatNumberAsc(tripId).stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                .map(Ticket::getSeatNumber)
                .collect(Collectors.toSet());
    }

    // Tạo danh sách mã ghế cho Dãy A và Dãy B dựa trên tổng số ghế của xe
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

    // Xử lý đặt vé cho danh sách ghế khách đã chọn
    @Transactional
    public List<Ticket> bookSeats(Trip trip, User user, String passengerName, String passengerPhone, List<String> selectedSeats) {
        if (passengerName == null || passengerName.trim().isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên hành khách!");
        }
        if (passengerPhone == null || !passengerPhone.trim().matches("^0\\d{9,10}$")) {
            throw new IllegalArgumentException("Số điện thoại hành khách không hợp lệ (gồm 10-11 chữ số, bắt đầu bằng số 0)!");
        }
        if (selectedSeats == null || selectedSeats.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế trên sơ đồ!");
        }

        // Khóa tuần tự theo từng chuyến xe để chống 2 người đặt cùng 1 ghế tại cùng 1 thời điểm
        Object lock = tripLocks.computeIfAbsent(trip.getId(), id -> new Object());
        synchronized (lock) {
            List<Ticket> createdTickets = new ArrayList<>();
            for (String seat : selectedSeats) {
                String cleanSeat = seat.trim().toUpperCase();
                if (ticketRepository.existsByTripIdAndSeatNumberAndStatusNot(trip.getId(), cleanSeat, "CANCELLED")) {
                    throw new IllegalStateException("Ghế " + cleanSeat + " vừa có hành khách khác đặt. Vui lòng chọn ghế khác!");
                }

                String ticketCode = "SGU-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
                Ticket ticket = new Ticket(
                        null,
                        ticketCode,
                        user,
                        trip,
                        passengerName.trim(),
                        passengerPhone.trim(),
                        cleanSeat,
                        trip.getPrice(),
                        "BOOKED",
                        LocalDateTime.now(),
                        null
                );
                createdTickets.add(ticketRepository.save(ticket));
            }
            return createdTickets;
        }
    }

    // Khách hàng tự hủy vé của chính mình khi vé chưa check-in
    public boolean cancelTicketByCustomer(Long ticketId, Long userId) {
        Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
        if (ticket != null
                && ticket.getUser() != null
                && ticket.getUser().getId().equals(userId)
                && "BOOKED".equalsIgnoreCase(ticket.getStatus())) {
            ticket.setStatus("CANCELLED");
            ticketRepository.save(ticket);
            return true;
        }
        return false;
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

    public void checkInTicket(Long ticketId, String staffName) {
        Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
        if (ticket != null && "BOOKED".equals(ticket.getStatus())) {
            ticket.setStatus("CHECKED_IN");
            ticket.setCheckedInBy(staffName);
            ticketRepository.save(ticket);
        }
    }

    public void cancelTicket(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId).orElse(null);
        if (ticket != null && !"CANCELLED".equals(ticket.getStatus())) {
            ticket.setStatus("CANCELLED");
            ticketRepository.save(ticket);
        }
    }

    public void saveTicket(Ticket ticket) {
        ticketRepository.save(ticket);
    }
}