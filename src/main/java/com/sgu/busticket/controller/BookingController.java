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

import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
public class BookingController {

    private final TripService tripService;
    private final TicketService ticketService;

    public BookingController(TripService tripService, TicketService ticketService) {
        this.tripService = tripService;
        this.ticketService = ticketService;
    }

    // 1. Hiển thị trang chọn ghế & nhập thông tin đặt vé
    @GetMapping("/booking/{tripId}")
    public String showSeatSelection(@PathVariable Long tripId, Model model) {
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            return "redirect:/";
        }

        int seatCount = (trip.getBus() != null && trip.getBus().getSeatCount() != null)
                ? trip.getBus().getSeatCount()
                : 40;

        Map<String, List<String>> seatLayout = ticketService.generateSeatLayout(seatCount);
        Set<String> bookedSeats = ticketService.getBookedSeatNumbers(tripId);

        model.addAttribute("trip", trip);
        model.addAttribute("rowA", seatLayout.get("rowA"));
        model.addAttribute("rowB", seatLayout.get("rowB"));
        model.addAttribute("bookedSeats", bookedSeats);
        model.addAttribute("availableCount", seatCount - bookedSeats.size());
        return "booking/seat-selection";
    }

    // 2. Xử lý xác nhận đặt vé
    @PostMapping("/booking/{tripId}")
    public String processBooking(@PathVariable Long tripId,
                                 @RequestParam String passengerName,
                                 @RequestParam String passengerPhone,
                                 @RequestParam(required = false) List<String> selectedSeats,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            return "redirect:/";
        }

        User currentUser = (User) session.getAttribute("currentUser");
        try {
            List<Ticket> booked = ticketService.bookSeats(trip, currentUser, passengerName, passengerPhone, selectedSeats);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đặt thành công " + booked.size() + " vé! Mã vé của bạn đã được lưu vào danh sách bên dưới.");
            return "redirect:/my-tickets";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/booking/" + tripId;
        }
    }

    // 3. Trang danh sách vé đã đặt của khách hàng (/my-tickets)
    @GetMapping("/my-tickets")
    public String viewMyTickets(HttpSession session, Model model) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        List<Ticket> myTickets = ticketService.getTicketsByUserId(currentUser.getId());
        model.addAttribute("tickets", myTickets);
        return "booking/my-tickets";
    }

    // 4. Khách hàng tự hủy vé trước khi lên xe
    @PostMapping("/my-tickets/cancel/{id}")
    public String cancelMyTicket(@PathVariable Long id,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        boolean cancelled = ticketService.cancelTicketByCustomer(id, currentUser.getId());
        if (cancelled) {
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy vé thành công. Ghế đã được mở lại trên hệ thống.");
        } else {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể hủy vé này (vé đã được check-in hoặc không hợp lệ).");
        }
        return "redirect:/my-tickets";
    }
}