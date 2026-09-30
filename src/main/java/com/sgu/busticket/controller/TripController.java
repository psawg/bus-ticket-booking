package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TripService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/trips")
public class TripController {

    private final TripService tripService;
    private final BusService busService;
    private final RouteService routeService;

    public TripController(
            TripService tripService,
            BusService busService,
            RouteService routeService) {

        this.tripService = tripService;
        this.busService = busService;
        this.routeService = routeService;
    }

    @GetMapping
    public String listTrips(Model model) {
        model.addAttribute("trips", tripService.getAllTrips());
        return "trip/list";
    }

    @GetMapping("/new")
    public String showAddForm(Model model) {

        model.addAttribute("trip", new Trip());

        model.addAttribute(
                "buses",
                busService.getAllBuses()
        );

        model.addAttribute(
                "routes",
                routeService.getAllRoutes()
        );

        return "trip/form";
    }

    @PostMapping("/save")
    public String saveTrip(@ModelAttribute Trip trip) {
        tripService.saveTrip(trip);

        return "redirect:/trips";
    }

    @GetMapping("/delete/{id}")
    public String deleteTrip(@PathVariable Long id) {
        tripService.deleteTrip(id);

        return "redirect:/trips";
    }
}