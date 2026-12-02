package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Ticket;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.id = :id")
    Optional<Ticket> findByIdForUpdate(@Param("id") Long id);

    List<Ticket> findAllByOrderByBookingTimeDesc();
    List<Ticket> findByTripIdOrderBySeatNumberAsc(Long tripId);
    List<Ticket> findByTripIdInOrderBySeatNumberAsc(Collection<Long> tripIds);

    List<Ticket> findByPaymentStatusAndStatusInAndTrip_DepartureTimeBetween(
            String paymentStatus, Collection<String> statuses, LocalDateTime from, LocalDateTime to);
    List<Ticket> findByUserIdOrderByBookingTimeDesc(Long userId);
    List<Ticket> findByPaymentRefOrderBySeatNumberAsc(String paymentRef);
    List<Ticket> findByStatusAndPaymentExpiresAtBefore(String status, LocalDateTime time);
    List<Ticket> findByPaymentStatusInOrderByCancelledAtDesc(Collection<String> paymentStatuses);
    Optional<Ticket> findByTicketCodeIgnoreCase(String ticketCode);
    long countByTripIdAndStatusNot(Long tripId, String status);
    boolean existsByTripIdAndSeatNumberAndStatusNot(Long tripId, String seatNumber, String status);
    List<Ticket> findByTicketCodeContainingIgnoreCaseOrPassengerPhoneContainingOrPassengerNameContainingIgnoreCase(
            String ticketCode, String passengerPhone, String passengerName);
}
