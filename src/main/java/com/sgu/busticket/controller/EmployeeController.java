package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
@RequestMapping("/employee")
public class EmployeeController {

    private final TripService tripService;
    private final TicketService ticketService;

    public EmployeeController(TripService tripService, TicketService ticketService) {
        this.tripService = tripService;
        this.ticketService = ticketService;
    }

    // 1. Trang danh sách chuyến xe phụ trách (/employee/trips)
    @GetMapping("/trips")
    public String listAssignedTrips(Model model) {
        List<Trip> trips = tripService.getAllTrips();
        Map<Long, Long> bookedSeatsMap = new HashMap<>();

        for (Trip trip : trips) {
            bookedSeatsMap.put(trip.getId(), ticketService.countBookedSeats(trip.getId()));
        }

        model.addAttribute("trips", trips);
        model.addAttribute("bookedSeatsMap", bookedSeatsMap);
        return "employee/trips";
    }

    // 2. Trang danh sách hành khách trên một chuyến xe cụ thể (/employee/trips/{id}/passengers)
    @GetMapping("/trips/{id}/passengers")
    public String viewTripPassengers(@PathVariable Long id, Model model) {
        Trip trip = tripService.getTripById(id);
        if (trip == null) {
            return "redirect:/employee/trips";
        }

        List<Ticket> tickets = ticketService.getTicketsByTripId(id);
        long checkedInCount = tickets.stream().filter(t -> "CHECKED_IN".equals(t.getStatus())).count();
        long bookedCount = tickets.stream().filter(t -> "BOOKED".equals(t.getStatus())).count();

        model.addAttribute("trip", trip);
        model.addAttribute("tickets", tickets);
        model.addAttribute("checkedInCount", checkedInCount);
        model.addAttribute("bookedCount", bookedCount);
        return "employee/trip-passengers";
    }

    // 3. Trang soát vé & tra cứu check-in tổng hợp (/employee/tickets)
    @GetMapping("/tickets")
    public String manageTickets(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false, defaultValue = "ALL") String status,
                                Model model) {
        List<Ticket> tickets = ticketService.searchTickets(keyword, status);
        model.addAttribute("tickets", tickets);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        return "employee/tickets";
    }

    // 4. Xử lý xác nhận hành khách lên xe (Check-in)
    @PostMapping("/tickets/check-in/{id}")
    public String checkInTicket(@PathVariable Long id,
                                @RequestParam(defaultValue = "/employee/tickets") String redirectTo,
                                HttpSession session) {
        User staff = (User) session.getAttribute("currentUser");
        String staffName = (staff != null) ? staff.getFullName() : "Nhân viên";
        ticketService.checkInTicket(id, staffName);
        return "redirect:" + redirectTo;
    }

    // 5. Xử lý hủy vé từ phía điều hành
    @PostMapping("/tickets/cancel/{id}")
    public String cancelTicket(@PathVariable Long id,
                               @RequestParam(defaultValue = "/employee/tickets") String redirectTo) {
        ticketService.cancelTicket(id);
        return "redirect:" + redirectTo;
    }

    // 6. Trang bán vé trực tiếp tại quầy (POS Offline) (/employee/pos)
    @GetMapping("/pos")
    public String showOfflinePos(@RequestParam(required = false) Long tripId, Model model) {
        List<Trip> trips = tripService.getAllTrips();
        model.addAttribute("trips", trips);

        Trip selectedTrip = null;
        if (tripId != null) {
            selectedTrip = tripService.getTripById(tripId);
        } else if (!trips.isEmpty()) {
            selectedTrip = trips.get(0);
        }

        if (selectedTrip != null) {
            int seatCount = (selectedTrip.getBus() != null && selectedTrip.getBus().getSeatCount() != null)
                    ? selectedTrip.getBus().getSeatCount() : 40;
            Map<String, List<String>> seatLayout = ticketService.generateSeatLayout(seatCount);
            Set<String> bookedSeats = ticketService.getBookedSeatNumbers(selectedTrip.getId());

            model.addAttribute("selectedTrip", selectedTrip);
            model.addAttribute("rowA", seatLayout.get("rowA"));
            model.addAttribute("rowB", seatLayout.get("rowB"));
            model.addAttribute("bookedSeats", bookedSeats);
            model.addAttribute("availableCount", seatCount - bookedSeats.size());
        }
        return "employee/pos";
    }

    // 7. Xử lý xuất vé trực tiếp tại quầy
    @PostMapping("/pos")
    public String processOfflineBooking(@RequestParam Long tripId,
                                        @RequestParam String passengerName,
                                        @RequestParam String passengerPhone,
                                        @RequestParam(required = false) String passengerEmail,
                                        @RequestParam(defaultValue = "CASH") String paymentMethod,
                                        @RequestParam(required = false) List<String> selectedSeats,
                                        RedirectAttributes redirectAttributes) {
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Chuyến xe không tồn tại!");
            return "redirect:/employee/pos";
        }
        try {
            List<Ticket> tickets = ticketService.bookSeatsOffline(
                    trip, passengerName, passengerPhone, passengerEmail, selectedSeats, paymentMethod);
            String codes = tickets.stream().map(Ticket::getTicketCode).collect(java.util.stream.Collectors.joining(", "));
            redirectAttributes.addFlashAttribute("successMessage",
                    "Xuất vé tại quầy thành công (" + tickets.size() + " vé): " + codes);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/employee/pos?tripId=" + tripId;
    }
}