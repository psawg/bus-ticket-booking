package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class HomeController {

    private final TripService tripService;
    private final RouteService routeService;
    private final BusService busService;
    private final TicketService ticketService;

    public HomeController(TripService tripService,
                          RouteService routeService,
                          BusService busService,
                          TicketService ticketService) {
        this.tripService = tripService;
        this.routeService = routeService;
        this.busService = busService;
        this.ticketService = ticketService;
    }

    @GetMapping("/")
    public String home(@RequestParam(required = false) String departure,
                       @RequestParam(required = false) String destination,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate,
                       @RequestParam(required = false, defaultValue = "time_asc") String sortBy,
                       Model model) {

        List<Trip> trips = tripService.getAllTrips();

        // 1. Lọc theo điểm đi
        if (departure != null && !departure.trim().isEmpty()) {
            String depKeyword = departure.trim().toLowerCase();
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && t.getRoute().getDeparture().toLowerCase().contains(depKeyword))
                    .collect(Collectors.toList());
        }

        // 2. Lọc theo điểm đến
        if (destination != null && !destination.trim().isEmpty()) {
            String destKeyword = destination.trim().toLowerCase();
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && t.getRoute().getDestination().toLowerCase().contains(destKeyword))
                    .collect(Collectors.toList());
        }

        // 3. Lọc theo ngày khởi hành
        if (departureDate != null) {
            trips = trips.stream()
                    .filter(t -> t.getDepartureTime() != null && t.getDepartureTime().toLocalDate().equals(departureDate))
                    .collect(Collectors.toList());
        }

        // 4. Sắp xếp kết quả
        switch (sortBy) {
            case "price_asc":
                trips.sort(Comparator.comparing(Trip::getPrice, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
            case "price_desc":
                trips.sort(Comparator.comparing(Trip::getPrice, Comparator.nullsLast(Comparator.reverseOrder())));
                break;
            default:
                trips.sort(Comparator.comparing(Trip::getDepartureTime, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
        }

        // 5. Tính số ghế còn trống cho từng chuyến xe
        Map<Long, Long> availableSeatsMap = new HashMap<>();
        for (Trip trip : trips) {
            int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null)
                    ? trip.getBus().getSeatCount() : 40;
            long booked = ticketService.countBookedSeats(trip.getId());
            availableSeatsMap.put(trip.getId(), Math.max(0, capacity - booked));
        }

        model.addAttribute("trips", trips);
        model.addAttribute("availableSeatsMap", availableSeatsMap);
        model.addAttribute("routes", routeService.getAllRoutes());
        model.addAttribute("departure", departure);
        model.addAttribute("destination", destination);
        model.addAttribute("departureDate", departureDate);
        model.addAttribute("sortBy", sortBy);

        // Số liệu tổng quan cho khu vực Admin / Nhân viên
        model.addAttribute("totalBuses", busService.getAllBuses().size());
        model.addAttribute("totalRoutes", routeService.getAllRoutes().size());
        model.addAttribute("totalTrips", tripService.getAllTrips().size());

        return "Home";
    }
}