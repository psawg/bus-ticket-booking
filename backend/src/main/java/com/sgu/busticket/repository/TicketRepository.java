package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findAllByOrderByBookingTimeDesc();
    List<Ticket> findByTripIdOrderBySeatNumberAsc(Long tripId);
    List<Ticket> findByTripIdInOrderBySeatNumberAsc(Collection<Long> tripIds);
    List<Ticket> findByUserIdOrderByBookingTimeDesc(Long userId);
    List<Ticket> findByPaymentRefOrderBySeatNumberAsc(String paymentRef);
    List<Ticket> findByStatusAndPaymentExpiresAtBefore(String status, LocalDateTime time);
    Optional<Ticket> findByTicketCodeIgnoreCase(String ticketCode);
    long countByTripIdAndStatusNot(Long tripId, String status);
    boolean existsByTripIdAndSeatNumberAndStatusNot(Long tripId, String seatNumber, String status);
    List<Ticket> findByTicketCodeContainingIgnoreCaseOrPassengerPhoneContainingOrPassengerNameContainingIgnoreCase(
            String ticketCode, String passengerPhone, String passengerName);
}