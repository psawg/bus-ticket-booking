package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

import java.util.List;

@Controller
public class StaffGraphQlController {

    public record OfflineBookingInput(String passengerName, String passengerPhone, String passengerEmail,
                                      String paymentMethod, List<String> seats, String couponCode) {
    }

    private final TripService tripService;
    private final TicketService ticketService;
    private final CurrentUser currentUser;

    public StaffGraphQlController(TripService tripService, TicketService ticketService, CurrentUser currentUser) {
        this.tripService = tripService;
        this.ticketService = ticketService;
        this.currentUser = currentUser;
    }

    // Bán vé tại quầy: thu tiền trực tiếp nên vé được BOOKED + PAID ngay
    @MutationMapping
    public List<Ticket> sellTicketsOffline(@Argument Long tripId, @Argument OfflineBookingInput input) {
        currentUser.requireRole("EMPLOYEE", "ADMIN");
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            throw new IllegalArgumentException("Chuyến xe không tồn tại!");
        }
        if (input.passengerName() == null || input.passengerName().isBlank()
                || input.passengerPhone() == null || input.passengerPhone().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại hành khách!");
        }
        return ticketService.bookSeatsOffline(trip, input.passengerName(), input.passengerPhone(),
                input.passengerEmail(), input.seats(), input.paymentMethod(), input.couponCode());
    }
}
