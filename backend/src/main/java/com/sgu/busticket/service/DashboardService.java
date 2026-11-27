package com.sgu.busticket.service;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class DashboardService {

    private static final Set<String> PAID_LIFECYCLE_STATUSES = Set.of("PAID", "REFUND_PENDING", "REFUNDED");
    private static final Set<String> REFUND_STATUSES = Set.of("REFUND_PENDING", "REFUNDED");

    public record RouteStat(String routeName, Double distance, int ticketsSold, BigDecimal revenue) {
    }

    public record TripStat(Trip trip, long sold, int capacity, int fillRate, BigDecimal revenue) {
    }

    public record ChartPoint(String label, BigDecimal value) {
    }

    public record DashboardData(BigDecimal totalRevenue, BigDecimal grossPaidRevenue, BigDecimal totalRefundAmount,
                                BigDecimal pendingRefundAmount, BigDecimal completedRefundAmount,
                                long pendingRefundCount, long validTicketCount, long checkedInCount,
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
    private final Clock clock;

    public DashboardService(TicketService ticketService, TripService tripService, RouteService routeService,
                            BusService busService, UserService userService, Clock clock) {
        this.ticketService = ticketService;
        this.tripService = tripService;
        this.routeService = routeService;
        this.busService = busService;
        this.userService = userService;
        this.clock = clock;
    }

    public DashboardData build() {
        List<Ticket> allTickets = ticketService.getAllTickets();
        List<Trip> allTrips = tripService.getAllTrips();
        List<Route> allRoutes = routeService.getAllRoutes();
        List<User> allUsers = userService.getAllUsers();

        List<Ticket> paidLifecycleTickets = allTickets.stream()
                .filter(this::isPaidLifecycle)
                .toList();

        BigDecimal grossPaidRevenue = paidLifecycleTickets.stream()
                .map(Ticket::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal pendingRefundAmount = paidLifecycleTickets.stream()
                .filter(t -> "REFUND_PENDING".equalsIgnoreCase(t.getPaymentStatus()))
                .map(this::effectiveRefundAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal completedRefundAmount = paidLifecycleTickets.stream()
                .filter(t -> "REFUNDED".equalsIgnoreCase(t.getPaymentStatus()))
                .map(this::effectiveRefundAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalRefundAmount = pendingRefundAmount.add(completedRefundAmount);
        BigDecimal netRevenue = grossPaidRevenue.subtract(totalRefundAmount).max(BigDecimal.ZERO);

        long pendingRefundCount = allTickets.stream()
                .filter(t -> "REFUND_PENDING".equalsIgnoreCase(t.getPaymentStatus()))
                .count();

        List<Ticket> validTickets = allTickets.stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()) && t.getTotalPrice() != null)
                .toList();

        long checkedInCount = allTickets.stream().filter(t -> "CHECKED_IN".equalsIgnoreCase(t.getStatus())).count();
        long bookedCount = allTickets.stream().filter(t -> "BOOKED".equalsIgnoreCase(t.getStatus())).count();
        long cancelledCount = allTickets.stream().filter(t -> "CANCELLED".equalsIgnoreCase(t.getStatus())).count();
        long customerCount = allUsers.stream().filter(u -> "CUSTOMER".equalsIgnoreCase(u.getRole())).count();
        long employeeCount = allUsers.stream().filter(u -> "EMPLOYEE".equalsIgnoreCase(u.getRole())).count();

        List<RouteStat> routeStats = new ArrayList<>();
        for (Route r : allRoutes) {
            int soldOnRoute = (int) validTickets.stream()
                    .filter(t -> t.getTrip() != null && t.getTrip().getRoute() != null
                            && t.getTrip().getRoute().getId().equals(r.getId()))
                    .count();
            BigDecimal revenue = paidLifecycleTickets.stream()
                    .filter(t -> t.getTrip() != null && t.getTrip().getRoute() != null
                            && t.getTrip().getRoute().getId().equals(r.getId()))
                    .map(this::netTicketRevenue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            routeStats.add(new RouteStat(r.getDeparture() + " ➔ " + r.getDestination(), r.getDistanceKm(),
                    soldOnRoute, revenue));
        }

        List<TripStat> tripStats = new ArrayList<>();
        for (Trip trip : allTrips) {
            long sold = ticketService.countBookedSeats(trip.getId());
            int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null) ? trip.getBus().getSeatCount() : 40;
            int fillRate = capacity > 0 ? (int) Math.round((sold * 100.0) / capacity) : 0;
            BigDecimal revenue = paidLifecycleTickets.stream()
                    .filter(t -> t.getTrip() != null && t.getTrip().getId().equals(trip.getId()))
                    .map(this::netTicketRevenue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            tripStats.add(new TripStat(trip, sold, capacity, fillRate, revenue));
        }

        List<Ticket> datedPaidTickets = paidLifecycleTickets.stream()
                .filter(t -> revenueTimestamp(t) != null)
                .toList();

        return new DashboardData(netRevenue, grossPaidRevenue, totalRefundAmount, pendingRefundAmount,
                completedRefundAmount, pendingRefundCount, validTickets.size(), checkedInCount, bookedCount,
                cancelledCount, busService.getAllBuses().size(), allRoutes.size(), allTrips.size(), customerCount,
                employeeCount, routeStats, tripStats, dailyRevenue(datedPaidTickets), monthlyRevenue(datedPaidTickets));
    }

    private boolean isPaidLifecycle(Ticket ticket) {
        if (ticket.getTotalPrice() == null || ticket.getPaymentStatus() == null) {
            return false;
        }
        return PAID_LIFECYCLE_STATUSES.contains(ticket.getPaymentStatus().toUpperCase(Locale.ROOT));
    }

    private BigDecimal effectiveRefundAmount(Ticket ticket) {
        if (ticket.getRefundAmount() == null || ticket.getPaymentStatus() == null) {
            return BigDecimal.ZERO;
        }
        if (!REFUND_STATUSES.contains(ticket.getPaymentStatus().toUpperCase(Locale.ROOT))) {
            return BigDecimal.ZERO;
        }
        return ticket.getRefundAmount().max(BigDecimal.ZERO);
    }

    private BigDecimal netTicketRevenue(Ticket ticket) {
        if (!isPaidLifecycle(ticket)) {
            return BigDecimal.ZERO;
        }
        return ticket.getTotalPrice().subtract(effectiveRefundAmount(ticket)).max(BigDecimal.ZERO);
    }

    private LocalDateTime revenueTimestamp(Ticket ticket) {
        return ticket.getPaidAt() != null ? ticket.getPaidAt() : ticket.getBookingTime();
    }

    // Doanh thu thực 14 ngày gần nhất theo múi giờ Việt Nam
    private List<ChartPoint> dailyRevenue(List<Ticket> tickets) {
        LocalDate today = LocalDate.now(clock);
        Map<LocalDate, BigDecimal> byDay = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            byDay.put(today.minusDays(i), BigDecimal.ZERO);
        }
        for (Ticket t : tickets) {
            LocalDateTime ts = revenueTimestamp(t);
            if (ts != null) {
                byDay.computeIfPresent(ts.toLocalDate(), (d, sum) -> sum.add(netTicketRevenue(t)));
            }
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM");
        return byDay.entrySet().stream().map(e -> new ChartPoint(fmt.format(e.getKey()), e.getValue())).toList();
    }

    // Doanh thu thực 12 tháng gần nhất theo múi giờ Việt Nam
    private List<ChartPoint> monthlyRevenue(List<Ticket> tickets) {
        YearMonth thisMonth = YearMonth.now(clock);
        Map<YearMonth, BigDecimal> byMonth = new LinkedHashMap<>();
        for (int i = 11; i >= 0; i--) {
            byMonth.put(thisMonth.minusMonths(i), BigDecimal.ZERO);
        }
        for (Ticket t : tickets) {
            LocalDateTime ts = revenueTimestamp(t);
            if (ts != null) {
                byMonth.computeIfPresent(YearMonth.from(ts), (m, sum) -> sum.add(netTicketRevenue(t)));
            }
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM/yyyy");
        return byMonth.entrySet().stream().map(e -> new ChartPoint(fmt.format(e.getKey()), e.getValue())).toList();
    }
}
