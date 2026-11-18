package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/trips")
public class TripController {

    private final TripService tripService;
    private final BusService busService;
    private final RouteService routeService;
    private final TicketService ticketService;

    public TripController(TripService tripService,
                          BusService busService,
                          RouteService routeService,
                          TicketService ticketService) {
        this.tripService = tripService;
        this.busService = busService;
        this.routeService = routeService;
        this.ticketService = ticketService;
    }

    @GetMapping
    public String listTrips(Model model) {
        model.addAttribute("trips", tripService.getAllTrips());
        return "trip/list";
    }

    @GetMapping({"/add", "/new"})
    public String showAddForm(Model model) {
        model.addAttribute("trip", new Trip());
        model.addAttribute("buses", busService.getAllBuses());
        model.addAttribute("routes", routeService.getAllRoutes());
        return "trip/form";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Trip trip = tripService.getTripById(id);
        if (trip == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy chuyến xe cần chỉnh sửa!");
            return "redirect:/trips";
        }
        model.addAttribute("trip", trip);
        model.addAttribute("buses", busService.getAllBuses());
        model.addAttribute("routes", routeService.getAllRoutes());
        return "trip/form";
    }

    @PostMapping("/save")
    public String saveTrip(@ModelAttribute Trip trip,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        String validationError = validateTrip(trip);
        if (validationError != null) {
            model.addAttribute("errorMessage", validationError);
            model.addAttribute("trip", trip);
            model.addAttribute("buses", busService.getAllBuses());
            model.addAttribute("routes", routeService.getAllRoutes());
            return "trip/form";
        }

        tripService.saveTrip(trip);
        redirectAttributes.addFlashAttribute("successMessage", "Lưu thông tin chuyến xe thành công!");
        return "redirect:/trips";
    }

    @GetMapping("/delete/{id}")
    public String deleteTrip(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        long bookedCount = ticketService.countBookedSeats(id);
        if (bookedCount > 0) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Không thể xóa chuyến xe #" + id + " vì đang có " + bookedCount + " vé đã đặt!");
            return "redirect:/trips";
        }
        try {
            tripService.deleteTrip(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa chuyến xe thành công!");
        } catch (DataIntegrityViolationException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Không thể xóa chuyến xe này vì đã phát sinh dữ liệu vé liên quan!");
        }
        return "redirect:/trips";
    }

    private String validateTrip(Trip trip) {
        if (trip.getRoute() == null || trip.getRoute().getId() == null) {
            return "Vui lòng chọn tuyến đường!";
        }
        if (trip.getBus() == null || trip.getBus().getId() == null) {
            return "Vui lòng chọn xe phụ trách!";
        }
        if (trip.getDepartureTime() == null || trip.getArrivalTime() == null) {
            return "Vui lòng nhập đầy đủ thời gian khởi hành và thời gian đến nơi!";
        }
        if (!trip.getArrivalTime().isAfter(trip.getDepartureTime())) {
            return "Thời gian đến nơi phải sau thời gian khởi hành!";
        }
        if (trip.getPrice() == null || trip.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            return "Giá vé phải lớn hơn 0 VNĐ!";
        }

        // Kiểm tra trùng lịch chạy của cùng 1 xe khách
        List<Trip> allTrips = tripService.getAllTrips();
        for (Trip existing : allTrips) {
            if (trip.getId() != null && trip.getId().equals(existing.getId())) {
                continue;
            }
            if (existing.getBus() != null && existing.getBus().getId().equals(trip.getBus().getId())
                    && existing.getDepartureTime() != null && existing.getArrivalTime() != null) {
                boolean isOverlap = trip.getDepartureTime().isBefore(existing.getArrivalTime())
                        && trip.getArrivalTime().isAfter(existing.getDepartureTime());
                if (isOverlap) {
                    return "Xe " + existing.getBus().getLicensePlate()
                            + " đã có lịch chạy chuyến #" + existing.getId()
                            + " từ " + existing.getDepartureTime() + " đến " + existing.getArrivalTime() + "!";
                }
            }
        }
        return null;
    }
}