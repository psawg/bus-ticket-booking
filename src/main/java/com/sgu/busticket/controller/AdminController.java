package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.service.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final UserService userService;
    private final BusService busService;
    private final RouteService routeService;
    private final TripService tripService;
    private final TicketService ticketService;

    public AdminController(UserService userService,
                           BusService busService,
                           RouteService routeService,
                           TripService tripService,
                           TicketService ticketService) {
        this.userService = userService;
        this.busService = busService;
        this.routeService = routeService;
        this.tripService = tripService;
        this.ticketService = ticketService;
    }

    // 1. Trang Thống kê Doanh thu & Vận hành (/admin/dashboard)
    @GetMapping("/dashboard")
    public String showDashboard(Model model) {
        List<Ticket> allTickets = ticketService.getAllTickets();
        List<Trip> allTrips = tripService.getAllTrips();
        List<Route> allRoutes = routeService.getAllRoutes();
        List<User> allUsers = userService.getAllUsers();

        BigDecimal totalRevenue = allTickets.stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()) && t.getTotalPrice() != null)
                .map(Ticket::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long validTicketCount = allTickets.stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                .count();
        long checkedInCount = allTickets.stream()
                .filter(t -> "CHECKED_IN".equalsIgnoreCase(t.getStatus()))
                .count();
        long bookedCount = allTickets.stream()
                .filter(t -> "BOOKED".equalsIgnoreCase(t.getStatus()))
                .count();
        long cancelledCount = allTickets.stream()
                .filter(t -> "CANCELLED".equalsIgnoreCase(t.getStatus()))
                .count();

        long customerCount = allUsers.stream().filter(u -> "CUSTOMER".equalsIgnoreCase(u.getRole())).count();
        long employeeCount = allUsers.stream().filter(u -> "EMPLOYEE".equalsIgnoreCase(u.getRole())).count();

        List<RouteStat> routeStats = new ArrayList<>();
        for (Route r : allRoutes) {
            List<Ticket> routeTickets = allTickets.stream()
                    .filter(t -> t.getTrip() != null
                            && t.getTrip().getRoute() != null
                            && t.getTrip().getRoute().getId().equals(r.getId())
                            && !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                    .collect(Collectors.toList());

            BigDecimal routeRevenue = routeTickets.stream()
                    .map(t -> t.getTotalPrice() != null ? t.getTotalPrice() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            routeStats.add(new RouteStat(
                    r.getDeparture() + " ➔ " + r.getDestination(),
                    r.getDistanceKm(),
                    routeTickets.size(),
                    routeRevenue
            ));
        }

        List<TripStat> tripStats = new ArrayList<>();
        for (Trip trip : allTrips) {
            long sold = ticketService.countBookedSeats(trip.getId());
            int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null) ? trip.getBus().getSeatCount() : 40;
            int fillRate = (capacity > 0) ? (int) Math.round((sold * 100.0) / capacity) : 0;
            BigDecimal tripRevenue = (trip.getPrice() != null)
                    ? trip.getPrice().multiply(BigDecimal.valueOf(sold))
                    : BigDecimal.ZERO;

            tripStats.add(new TripStat(trip, sold, capacity, fillRate, tripRevenue));
        }

        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("validTicketCount", validTicketCount);
        model.addAttribute("checkedInCount", checkedInCount);
        model.addAttribute("bookedCount", bookedCount);
        model.addAttribute("cancelledCount", cancelledCount);
        model.addAttribute("totalBuses", busService.getAllBuses().size());
        model.addAttribute("totalRoutes", allRoutes.size());
        model.addAttribute("totalTrips", allTrips.size());
        model.addAttribute("customerCount", customerCount);
        model.addAttribute("employeeCount", employeeCount);
        model.addAttribute("routeStats", routeStats);
        model.addAttribute("tripStats", tripStats);

        return "admin/dashboard";
    }

    // 2. Trang Quản lý Người dùng & Nhân viên (/admin/users)
    @GetMapping("/users")
    public String listUsers(@RequestParam(required = false, defaultValue = "ALL") String role,
                            Model model) {
        List<User> users = userService.getAllUsers();
        if (role != null && !"ALL".equalsIgnoreCase(role)) {
            users = users.stream()
                    .filter(u -> role.equalsIgnoreCase(u.getRole()))
                    .collect(Collectors.toList());
        }

        model.addAttribute("users", users);
        model.addAttribute("selectedRole", role);
        User defaultUser = new User();
        defaultUser.setRole("EMPLOYEE");
        model.addAttribute("newUser", defaultUser);
        return "admin/users";
    }

    // Cấp tài khoản mới (Hỗ trợ đầy đủ thông tin nhân sự khi tạo EMPLOYEE)
    @PostMapping("/users/create")
    public String createUser(@ModelAttribute("newUser") User newUser,
                             RedirectAttributes redirectAttributes) {
        String cleanUsername = newUser.getUsername().trim();
        boolean exists = userService.getAllUsers().stream()
                .anyMatch(u -> u.getUsername().equalsIgnoreCase(cleanUsername));

        if (exists) {
            redirectAttributes.addFlashAttribute("errorMessage", "Tên đăng nhập '" + cleanUsername + "' đã tồn tại!");
            return "redirect:/admin/users";
        }

        newUser.setUsername(cleanUsername);
        newUser.setPassword(userService.hashPassword(newUser.getPassword()));
        newUser.setStatus("ACTIVE");
        if (newUser.getRole() == null || newUser.getRole().isEmpty()) {
            newUser.setRole("EMPLOYEE");
        }
        userService.saveUser(newUser);
        redirectAttributes.addFlashAttribute("successMessage", "Đã cấp tài khoản " + cleanUsername + " (" + newUser.getRole() + ") thành công!");
        return "redirect:/admin/users";
    }

    // Cập nhật vai trò & thông tin nhân sự (khi Admin nâng quyền hoặc điều chuyển nhân viên)
    @PostMapping("/users/update-role/{id}")
    public String updateUserRoleAndStaffInfo(@PathVariable Long id,
                                             @RequestParam String role,
                                             @RequestParam(required = false) String employeeCode,
                                             @RequestParam(required = false) String cccd,
                                             @RequestParam(required = false) String department,
                                             @RequestParam(required = false) String workingStation,
                                             HttpSession session,
                                             RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser != null && currentUser.getId().equals(id) && !"ADMIN".equals(role)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể tự hạ quyền của tài khoản Admin đang đăng nhập!");
            return "redirect:/admin/users";
        }

        User target = userService.getUserById(id);
        if (target != null) {
            target.setRole(role);
            target.setEmployeeCode(employeeCode != null && !employeeCode.trim().isEmpty() ? employeeCode.trim() : null);
            target.setCccd(cccd != null && !cccd.trim().isEmpty() ? cccd.trim() : null);
            target.setDepartment(department != null && !department.trim().isEmpty() ? department.trim() : null);
            target.setWorkingStation(workingStation != null && !workingStation.trim().isEmpty() ? workingStation.trim() : null);
            userService.saveUser(target);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật phân quyền & hồ sơ cho tài khoản " + target.getUsername() + ".");
        }
        return "redirect:/admin/users";
    }

    // Khóa hoặc Mở khóa tài khoản (ACTIVE <-> LOCKED)
    @PostMapping("/users/toggle-status/{id}")
    public String toggleUserStatus(@PathVariable Long id,
                                   HttpSession session,
                                   RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser != null && currentUser.getId().equals(id)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể tự khóa tài khoản đang đăng nhập!");
            return "redirect:/admin/users";
        }

        User target = userService.getUserById(id);
        if (target != null) {
            String newStatus = "LOCKED".equalsIgnoreCase(target.getStatus()) ? "ACTIVE" : "LOCKED";
            target.setStatus(newStatus);
            userService.saveUser(target);
            redirectAttributes.addFlashAttribute("successMessage",
                    ("LOCKED".equals(newStatus) ? "Đã khóa" : "Đã mở khóa") + " tài khoản " + target.getUsername() + ".");
        }
        return "redirect:/admin/users";
    }

    // Xóa tài khoản người dùng
    @PostMapping("/users/delete/{id}")
    public String deleteUser(@PathVariable Long id,
                             HttpSession session,
                             RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser != null && currentUser.getId().equals(id)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể xóa tài khoản quản trị đang đăng nhập!");
            return "redirect:/admin/users";
        }

        userService.deleteUser(id);
        redirectAttributes.addFlashAttribute("successMessage", "Đã xóa tài khoản khỏi hệ thống.");
        return "redirect:/admin/users";
    }

    // 3. Trang Quản lý Toàn bộ Vé (/admin/tickets)
    @GetMapping("/tickets")
    public String manageAllTickets(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false, defaultValue = "ALL") String status,
                                   Model model) {
        List<Ticket> tickets = ticketService.searchTickets(keyword, status);
        model.addAttribute("tickets", tickets);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        return "admin/tickets";
    }

    @PostMapping("/tickets/cancel/{id}")
    public String cancelTicketByAdmin(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        ticketService.cancelTicket(id);
        redirectAttributes.addFlashAttribute("successMessage", "Quản trị viên đã hủy vé thành công.");
        return "redirect:/admin/tickets";
    }

    public static class RouteStat {
        private final String routeName;
        private final Object distance;
        private final int ticketsSold;
        private final BigDecimal revenue;

        public RouteStat(String routeName, Object distance, int ticketsSold, BigDecimal revenue) {
            this.routeName = routeName;
            this.distance = distance;
            this.ticketsSold = ticketsSold;
            this.revenue = revenue;
        }

        public String getRouteName() { return routeName; }
        public Object getDistance() { return distance; }
        public int getTicketsSold() { return ticketsSold; }
        public BigDecimal getRevenue() { return revenue; }
    }

    public static class TripStat {
        private final Trip trip;
        private final long sold;
        private final int capacity;
        private final int fillRate;
        private final BigDecimal revenue;

        public TripStat(Trip trip, long sold, int capacity, int fillRate, BigDecimal revenue) {
            this.trip = trip;
            this.sold = sold;
            this.capacity = capacity;
            this.fillRate = fillRate;
            this.revenue = revenue;
        }

        public Trip getTrip() { return trip; }
        public long getSold() { return sold; }
        public int getCapacity() { return capacity; }
        public int getFillRate() { return fillRate; }
        public BigDecimal getRevenue() { return revenue; }
    }
}