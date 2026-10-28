package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TripService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.util.List;

@Controller
public class BusTicketGraphQLController {

    private final TripService tripService;
    private final BusService busService;
    private final RouteService routeService;

    // Inject các Service đã có sẵn
    public BusTicketGraphQLController(TripService tripService, BusService busService, RouteService routeService) {
        this.tripService = tripService;
        this.busService = busService;
        this.routeService = routeService;
    }

    // --- XỬ LÝ TRUY VẤN CHUYẾN XE (TRIP) ---

    @QueryMapping
    public List<Trip> allTrips() {
        return tripService.getAllTrips();
    }

    @QueryMapping
    public Trip tripById(@Argument Long id) {
        return tripService.getTripById(id);
    }

    // --- XỬ LÝ TRUY VẤN XE (BUS) ---

    @QueryMapping
    public List<Bus> allBuses() {
        return busService.getAllBuses();
    }

    @QueryMapping
    public Bus busById(@Argument Long id) {
        return busService.getBusById(id);
    }

    // --- XỬ LÝ TRUY VẤN TUYẾN ĐƯỜNG (ROUTE) ---

    @QueryMapping
    public List<Route> allRoutes() {
        return routeService.getAllRoutes();
    }

    @QueryMapping
    public Route routeById(@Argument Long id) {
        return routeService.getRouteById(id);
    }
}