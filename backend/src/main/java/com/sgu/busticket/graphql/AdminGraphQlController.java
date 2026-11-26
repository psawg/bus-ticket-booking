package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.DashboardService;
import com.sgu.busticket.service.PageResult;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import com.sgu.busticket.service.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Controller
public class AdminGraphQlController {

    public record BusInput(Long id, String licensePlate, String busName, Integer seatCount) {
    }

    public record RouteInput(Long id, String departure, String destination, Double distanceKm) {
    }

    public record TripInput(Long id, Long routeId, Long busId, String departureTime, String arrivalTime, Double price) {
    }

    public record CreateUserInput(String username, String password, String fullName, String phone, String email,
                                  String role, String employeeCode, String cccd, String department,
                                  String workingStation) {
    }

    public record UpdateRoleInput(String role, String employeeCode, String cccd, String department,
                                  String workingStation) {
    }

    private static final int PAGE_SIZE = 10;

    private final BusService busService;
    private final RouteService routeService;
    private final TripService tripService;
    private final TicketService ticketService;
    private final UserService userService;
    private final DashboardService dashboardService;
    private final CurrentUser currentUser;

    public AdminGraphQlController(BusService busService, RouteService routeService, TripService tripService,
                                  TicketService ticketService, UserService userService,
                                  DashboardService dashboardService, CurrentUser currentUser) {
        this.busService = busService;
        this.routeService = routeService;
        this.tripService = tripService;
        this.ticketService = ticketService;
        this.userService = userService;
        this.dashboardService = dashboardService;
        this.currentUser = currentUser;
    }

    private User requireAdmin() {
        return currentUser.requireRole("ADMIN");
    }

    // ==================== DASHBOARD & DANH SÁCH ====================

    @QueryMapping
    public DashboardService.DashboardData dashboard() {
        requireAdmin();
        return dashboardService.build();
    }

    @QueryMapping
    public PageResult<User> users(@Argument String role, @Argument Integer page) {
        requireAdmin();
        List<User> users = userService.getAllUsers().stream()
                .filter(u -> role == null || "ALL".equalsIgnoreCase(role) || role.equalsIgnoreCase(u.getRole()))
                .toList();
        return PageResult.of(users, page == null ? 1 : page, PAGE_SIZE);
    }

    @QueryMapping
    public PageResult<Ticket> adminTickets(@Argument String keyword, @Argument String status, @Argument Integer page) {
        requireAdmin();
        String safeStatus = (status == null || status.isBlank()) ? "ALL" : status;
        return PageResult.of(ticketService.searchTickets(keyword, safeStatus), page == null ? 1 : page, PAGE_SIZE);
    }

    // ==================== XE / TUYẾN / CHUYẾN ====================

    @MutationMapping
    public Bus saveBus(@Argument BusInput input) {
        requireAdmin();
        Bus bus = new Bus();
        bus.setId(input.id());
        bus.setLicensePlate(input.licensePlate());
        bus.setBusName(input.busName());
        bus.setSeatCount(input.seatCount());
        return busService.validateAndSave(bus);
    }

    @MutationMapping
    public boolean deleteBus(@Argument Long id) {
        requireAdmin();
        busService.delete(id);
        return true;
    }

    @MutationMapping
    public Route saveRoute(@Argument RouteInput input) {
        requireAdmin();
        Route route = new Route();
        route.setId(input.id());
        route.setDeparture(input.departure());
        route.setDestination(input.destination());
        route.setDistanceKm(input.distanceKm());
        return routeService.validateAndSave(route);
    }

    @MutationMapping
    public boolean deleteRoute(@Argument Long id) {
        requireAdmin();
        routeService.delete(id);
        return true;
    }

    @MutationMapping
    public Trip saveTrip(@Argument TripInput input) {
        requireAdmin();
        Trip trip = new Trip();
        trip.setId(input.id());
        trip.setRoute(input.routeId() == null ? null : routeService.getRouteById(input.routeId()));
        trip.setBus(input.busId() == null ? null : busService.getBusById(input.busId()));
        trip.setDepartureTime(parseDateTime(input.departureTime()));
        trip.setArrivalTime(parseDateTime(input.arrivalTime()));
        trip.setPrice(input.price() == null ? null : BigDecimal.valueOf(input.price()));
        return tripService.validateAndSave(trip);
    }

    @MutationMapping
    public boolean deleteTrip(@Argument Long id) {
        requireAdmin();
        tripService.delete(id);
        return true;
    }

    // ==================== NGƯỜI DÙNG ====================

    @MutationMapping
    public User createUser(@Argument CreateUserInput input) {
        requireAdmin();
        if (input.username() == null || input.username().isBlank()
                || input.password() == null || input.password().isBlank()
                || input.fullName() == null || input.fullName().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập đầy đủ Họ tên, Tên đăng nhập và Mật khẩu!");
        }
        String cleanUsername = input.username().trim();
        boolean exists = userService.getAllUsers().stream().anyMatch(u -> u.getUsername().equalsIgnoreCase(cleanUsername));
        if (exists) {
            throw new IllegalArgumentException("Tên đăng nhập '" + cleanUsername + "' đã tồn tại!");
        }

        User user = new User();
        user.setUsername(cleanUsername);
        user.setPassword(userService.hashPassword(input.password()));
        user.setFullName(input.fullName().trim());
        user.setPhone(input.phone());
        user.setEmail(input.email());
        user.setRole(input.role() == null || input.role().isBlank() ? "EMPLOYEE" : input.role());
        user.setStatus("ACTIVE");
        applyStaffInfo(user, input.employeeCode(), input.cccd(), input.department(), input.workingStation());
        userService.saveUser(user);
        return user;
    }

    @MutationMapping
    public User updateUserRole(@Argument Long id, @Argument UpdateRoleInput input) {
        User admin = requireAdmin();
        if (admin.getId().equals(id) && !"ADMIN".equals(input.role())) {
            throw new IllegalArgumentException("Không thể tự hạ quyền của tài khoản Admin đang đăng nhập!");
        }
        User target = findUser(id);
        target.setRole(input.role());
        applyStaffInfo(target, input.employeeCode(), input.cccd(), input.department(), input.workingStation());
        userService.saveUser(target);
        return target;
    }

    @MutationMapping
    public User toggleUserStatus(@Argument Long id) {
        User admin = requireAdmin();
        if (admin.getId().equals(id)) {
            throw new IllegalArgumentException("Không thể tự khóa tài khoản đang đăng nhập!");
        }
        User target = findUser(id);
        target.setStatus("LOCKED".equalsIgnoreCase(target.getStatus()) ? "ACTIVE" : "LOCKED");
        userService.saveUser(target);
        return target;
    }

    @MutationMapping
    public boolean deleteUser(@Argument Long id) {
        User admin = requireAdmin();
        if (admin.getId().equals(id)) {
            throw new IllegalArgumentException("Không thể xóa tài khoản quản trị đang đăng nhập!");
        }
        try {
            userService.deleteUser(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Không thể xóa tài khoản này vì đã phát sinh dữ liệu vé/đánh giá liên quan. Hãy khóa tài khoản thay vì xóa!");
        }
        return true;
    }

    private User findUser(Long id) {
        User user = userService.getUserById(id);
        if (user == null) {
            throw new IllegalArgumentException("Không tìm thấy tài khoản!");
        }
        return user;
    }

    private static void applyStaffInfo(User user, String employeeCode, String cccd, String department, String station) {
        user.setEmployeeCode(blankToNull(employeeCode));
        user.setCccd(blankToNull(cccd));
        user.setDepartment(blankToNull(department));
        user.setWorkingStation(blankToNull(station));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    // Nhận định dạng của <input type="datetime-local">: yyyy-MM-ddTHH:mm
    private static LocalDateTime parseDateTime(String value) {
        return (value == null || value.isBlank()) ? null : LocalDateTime.parse(value.trim());
    }
}
