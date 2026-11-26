package com.sgu.busticket.service;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    public record RouteStat(String routeName, Double distance, int ticketsSold, BigDecimal revenue) {
    }

    public record TripStat(Trip trip, long sold, int capacity, int fillRate, BigDecimal revenue) {
    }

    public record ChartPoint(String label, BigDecimal value) {
    }

    public record DashboardData(BigDecimal totalRevenue, long validTicketCount, long checkedInCount,
                                long bookedCount, long cancelledCount, int totalBuses, int totalRoutes,
                                int totalTrips, long customerCount, long employeeCount,
                                List<RouteStat> routeStats, List<TripStat> tripStats,
                                List<ChartPoint> dailyRevenue, List<ChartPoint> monthlyRevenue) {
    }

    private final TicketService ticketService;
    private final TripService tripService;
    private final RouteService routeService;
    private final BusService busService;
    private final UserService userService;

    public DashboardService(TicketService ticketService, TripService tripService, RouteService routeService,
                            BusService busService, UserService userService) {
        this.ticketService = ticketService;
        this.tripService = tripService;
        this.routeService = routeService;
        this.busService = busService;
        this.userService = userService;
    }

    public DashboardData build() {
        List<Ticket> allTickets = ticketService.getAllTickets();
        List<Trip> allTrips = tripService.getAllTrips();
        List<Route> allRoutes = routeService.getAllRoutes();
        List<User> allUsers = userService.getAllUsers();

        List<Ticket> validTickets = allTickets.stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()) && t.getTotalPrice() != null)
                .toList();
        BigDecimal totalRevenue = validTickets.stream().map(Ticket::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);

        long checkedInCount = allTickets.stream().filter(t -> "CHECKED_IN".equalsIgnoreCase(t.getStatus())).count();
        long bookedCount = allTickets.stream().filter(t -> "BOOKED".equalsIgnoreCase(t.getStatus())).count();
        long cancelledCount = allTickets.stream().filter(t -> "CANCELLED".equalsIgnoreCase(t.getStatus())).count();
        long customerCount = allUsers.stream().filter(u -> "CUSTOMER".equalsIgnoreCase(u.getRole())).count();
        long employeeCount = allUsers.stream().filter(u -> "EMPLOYEE".equalsIgnoreCase(u.getRole())).count();

        List<RouteStat> routeStats = new ArrayList<>();
        for (Route r : allRoutes) {
            List<Ticket> routeTickets = validTickets.stream()
                    .filter(t -> t.getTrip() != null && t.getTrip().getRoute() != null
                            && t.getTrip().getRoute().getId().equals(r.getId()))
                    .toList();
            BigDecimal revenue = routeTickets.stream().map(Ticket::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
            routeStats.add(new RouteStat(r.getDeparture() + " ➔ " + r.getDestination(), r.getDistanceKm(),
                    routeTickets.size(), revenue));
        }

        List<TripStat> tripStats = new ArrayList<>();
        for (Trip trip : allTrips) {
            long sold = ticketService.countBookedSeats(trip.getId());
            int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null) ? trip.getBus().getSeatCount() : 40;
            int fillRate = capacity > 0 ? (int) Math.round((sold * 100.0) / capacity) : 0;
            BigDecimal revenue = trip.getPrice() != null ? trip.getPrice().multiply(BigDecimal.valueOf(sold)) : BigDecimal.ZERO;
            tripStats.add(new TripStat(trip, sold, capacity, fillRate, revenue));
        }

        List<Ticket> datedTickets = validTickets.stream().filter(t -> t.getBookingTime() != null).toList();
        return new DashboardData(totalRevenue, validTickets.size(), checkedInCount, bookedCount, cancelledCount,
                busService.getAllBuses().size(), allRoutes.size(), allTrips.size(), customerCount, employeeCount,
                routeStats, tripStats, dailyRevenue(datedTickets), monthlyRevenue(datedTickets));
    }

    // Doanh thu 14 ngày gần nhất (kể cả ngày không có vé = 0)
    private List<ChartPoint> dailyRevenue(List<Ticket> tickets) {
        LocalDate today = LocalDate.now();
        Map<LocalDate, BigDecimal> byDay = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            byDay.put(today.minusDays(i), BigDecimal.ZERO);
        }
        for (Ticket t : tickets) {
            byDay.computeIfPresent(t.getBookingTime().toLocalDate(), (d, sum) -> sum.add(t.getTotalPrice()));
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM");
        return byDay.entrySet().stream().map(e -> new ChartPoint(fmt.format(e.getKey()), e.getValue())).toList();
    }

    // Doanh thu 12 tháng gần nhất
    private List<ChartPoint> monthlyRevenue(List<Ticket> tickets) {
        YearMonth thisMonth = YearMonth.now();
        Map<YearMonth, BigDecimal> byMonth = new LinkedHashMap<>();
        for (int i = 11; i >= 0; i--) {
            byMonth.put(thisMonth.minusMonths(i), BigDecimal.ZERO);
        }
        for (Ticket t : tickets) {
            byMonth.computeIfPresent(YearMonth.from(t.getBookingTime()), (m, sum) -> sum.add(t.getTotalPrice()));
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM/yyyy");
        return byMonth.entrySet().stream().map(e -> new ChartPoint(fmt.format(e.getKey()), e.getValue())).toList();
    }
}
