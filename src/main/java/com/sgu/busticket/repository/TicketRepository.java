package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findAllByOrderByBookingTimeDesc();
    List<Ticket> findByTripIdOrderBySeatNumberAsc(Long tripId);
    List<Ticket> findByUserIdOrderByBookingTimeDesc(Long userId);
    long countByTripIdAndStatusNot(Long tripId, String status);
    boolean existsByTripIdAndSeatNumberAndStatusNot(Long tripId, String seatNumber, String status);
    List<Ticket> findByTicketCodeContainingIgnoreCaseOrPassengerPhoneContainingOrPassengerNameContainingIgnoreCase(
            String ticketCode, String passengerPhone, String passengerName);
}