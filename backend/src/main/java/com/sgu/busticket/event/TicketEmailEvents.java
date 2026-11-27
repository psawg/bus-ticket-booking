package com.sgu.busticket.event;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

/**
 * Các sự kiện miền bất biến (snapshot DTO) phục vụ gửi email bất đồng bộ sau khi transaction commit,
 * tránh lỗi LazyInitializationException trên luồng nền.
 */
public final class TicketEmailEvents {

    private TicketEmailEvents() {
    }

    public record TicketEmailSnapshot(
            Long ticketId,
            String ticketCode,
            String passengerName,
            String passengerPhone,
            String routeLabel,
            LocalDateTime departureTime,
            String busName,
            String licensePlate,
            String seatNumber,
            BigDecimal totalPrice,
            String paymentStatus,
            String cancelReason,
            BigDecimal refundAmount,
            String refundBankSummary,
            LocalDateTime refundedAt,
            String refundNote
    ) {
        public static TicketEmailSnapshot from(Ticket ticket) {
            Trip trip = ticket.getTrip();
            String routeLabel = (trip != null && trip.getRoute() != null)
                    ? trip.getRoute().getDeparture() + " → " + trip.getRoute().getDestination()
                    : "—";
            LocalDateTime departureTime = trip != null ? trip.getDepartureTime() : null;
            String busName = (trip != null && trip.getBus() != null) ? trip.getBus().getBusName() : "—";
            String licensePlate = (trip != null && trip.getBus() != null) ? trip.getBus().getLicensePlate() : "—";

            String bankSummary = Stream.of(
                            ticket.getRefundBankName(),
                            ticket.getRefundAccountNumber(),
                            ticket.getRefundAccountHolder()
                    )
                    .filter(v -> v != null && !v.isBlank())
                    .map(String::trim)
                    .reduce((a, b) -> a + " · " + b)
                    .orElse(null);

            return new TicketEmailSnapshot(
                    ticket.getId(),
                    ticket.getTicketCode(),
                    ticket.getPassengerName(),
                    ticket.getPassengerPhone(),
                    routeLabel,
                    departureTime,
                    busName,
                    licensePlate,
                    ticket.getSeatNumber(),
                    ticket.getTotalPrice(),
                    ticket.getPaymentStatus(),
                    ticket.getCancelReason(),
                    ticket.getRefundAmount(),
                    bankSummary,
                    ticket.getRefundedAt(),
                    ticket.getRefundNote()
            );
        }
    }

    public record TicketsPaidEvent(String recipientEmail, String paymentRef, List<TicketEmailSnapshot> tickets) {
    }

    public record TicketCancelledEvent(String recipientEmail, TicketEmailSnapshot ticket) {
    }

    public record TicketRefundedEvent(String recipientEmail, TicketEmailSnapshot ticket) {
    }
}
