package com.sgu.busticket.controller;

import com.sgu.busticket.config.ImageHelper;
import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.BusService;
import com.sgu.busticket.service.QrCodeService;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class BusTicketGraphQLController {

    private final TripService tripService;
    private final BusService busService;
    private final RouteService routeService;
    private final TicketService ticketService;
    private final QrCodeService qrCodeService;
    private final ImageHelper imageHelper;
    private final CurrentUser currentUser;

    public BusTicketGraphQLController(TripService tripService,
                                      BusService busService,
                                      RouteService routeService,
                                      TicketService ticketService,
                                      QrCodeService qrCodeService,
                                      ImageHelper imageHelper,
                                      CurrentUser currentUser) {
        this.tripService = tripService;
        this.busService = busService;
        this.routeService = routeService;
        this.ticketService = ticketService;
        this.qrCodeService = qrCodeService;
        this.imageHelper = imageHelper;
        this.currentUser = currentUser;
    }

    @SchemaMapping(typeName = "Ticket", field = "qrPayload")
    public String qrPayload(Ticket ticket) {
        return qrCodeService.qrPayloadFor(ticket);
    }

    @SchemaMapping(typeName = "Ticket", field = "qrCodeDataUrl")
    public String qrCodeDataUrl(Ticket ticket) {
        return qrCodeService.qrCodeDataUrlFor(ticket);
    }

    // ==================== BATCH MAPPING (CHỐNG N+1 QUERY) ====================

    @BatchMapping(typeName = "Trip", field = "availableSeats")
    public Map<Trip, Integer> availableSeats(List<Trip> trips) {
        List<Long> tripIds = trips.stream().map(Trip::getId).toList();
        Map<Long, List<Ticket>> ticketsByTrip = ticketService.getTicketsGroupedByTripIds(tripIds);

        Map<Trip, Integer> result = new HashMap<>();
        for (Trip trip : trips) {
            int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null)
                    ? trip.getBus().getSeatCount() : 40;
            long booked = ticketsByTrip.getOrDefault(trip.getId(), List.of()).stream()
                    .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                    .count();
            result.put(trip, (int) Math.max(0, capacity - booked));
        }
        return result;
    }

    @BatchMapping(typeName = "Trip", field = "bookedSeats")
    public Map<Trip, List<String>> bookedSeats(List<Trip> trips) {
        List<Long> tripIds = trips.stream().map(Trip::getId).toList();
        Map<Long, List<Ticket>> ticketsByTrip = ticketService.getTicketsGroupedByTripIds(tripIds);

        Map<Trip, List<String>> result = new HashMap<>();
        for (Trip trip : trips) {
            List<String> seats = ticketsByTrip.getOrDefault(trip.getId(), List.of()).stream()
                    .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                    .map(Ticket::getSeatNumber)
                    .toList();
            result.put(trip, seats);
        }
        return result;
    }

    // Danh sách vé chứa tên/SĐT hành khách -> chỉ Nhân viên/Admin được xem
    @BatchMapping(typeName = "Trip", field = "tickets")
    public Map<Trip, List<Ticket>> tickets(List<Trip> trips) {
        currentUser.requireRole("EMPLOYEE", "ADMIN");
        List<Long> tripIds = trips.stream().map(Trip::getId).toList();
        Map<Long, List<Ticket>> ticketsByTrip = ticketService.getTicketsGroupedByTripIds(tripIds);

        Map<Trip, List<Ticket>> result = new HashMap<>();
        for (Trip trip : trips) {
            result.put(trip, ticketsByTrip.getOrDefault(trip.getId(), List.of()));
        }
        return result;
    }

    // ==================== QUERIES ====================

    @QueryMapping
    public List<Trip> allTrips() {
        return tripService.getAllTrips();
    }

    @QueryMapping
    public Trip tripById(@Argument Long id) {
        return tripService.getTripById(id);
    }

    @QueryMapping
    public List<Trip> searchTrips(@Argument String departure,
                                  @Argument String destination,
                                  @Argument String departureDate,
                                  @Argument String busType,
                                  @Argument String timeSlot,
                                  @Argument String sortBy) {
        List<Trip> trips = tripService.getAllTrips();

        if (departure != null && !departure.trim().isEmpty()) {
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && matchesKeyword(t.getRoute().getDeparture(), departure))
                    .collect(Collectors.toList());
        }

        if (destination != null && !destination.trim().isEmpty()) {
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && matchesKeyword(t.getRoute().getDestination(), destination))
                    .collect(Collectors.toList());
        }

        if (departureDate != null && !departureDate.trim().isEmpty()) {
            LocalDate targetDate = LocalDate.parse(departureDate.trim());
            trips = trips.stream()
                    .filter(t -> t.getDepartureTime() != null && t.getDepartureTime().toLocalDate().equals(targetDate))
                    .collect(Collectors.toList());
        }

        if (busType != null && !busType.trim().isEmpty() && !"ALL".equalsIgnoreCase(busType)) {
            trips = trips.stream()
                    .filter(t -> t.getBus() != null && imageHelper.busTypeCode(t.getBus().getBusName()).equalsIgnoreCase(busType.trim()))
                    .collect(Collectors.toList());
        }

        if (timeSlot != null && !timeSlot.trim().isEmpty() && !"ALL".equalsIgnoreCase(timeSlot)) {
            trips = trips.stream()
                    .filter(t -> imageHelper.matchesTimeSlot(t.getDepartureTime(), timeSlot.trim()))
                    .collect(Collectors.toList());
        }

        String sort = (sortBy != null) ? sortBy : "time_asc";
        switch (sort) {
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

        return trips;
    }

    // Chỉ Nhân viên/Admin đã đăng nhập mới được tra cứu thông tin hành khách (tên, SĐT, email...)
    @QueryMapping
    public List<Ticket> searchTickets(@Argument String keyword, @Argument String status) {
        requireStaffUser();
        String safeStatus = (status == null || status.trim().isEmpty()) ? "ALL" : status.trim();
        return ticketService.searchTickets(keyword, safeStatus);
    }

    // Màn hình duyệt hoàn tiền cho Nhân viên/Admin (mặc định lọc REFUND_PENDING)
    @QueryMapping
    public List<Ticket> refundTickets(@Argument String keyword, @Argument String paymentStatus) {
        requireStaffUser();
        return ticketService.searchRefundTickets(keyword, paymentStatus);
    }

    // Tra cứu nhanh vé bằng nội dung mã QR (chỉ Nhân viên/Admin)
    @QueryMapping
    public TicketService.QrScanResult ticketByQr(@Argument String qrContent, @Argument Long expectedTripId) {
        requireStaffUser();
        return ticketService.lookupTicketByQr(qrContent, expectedTripId);
    }

    @QueryMapping
    public List<Bus> allBuses() {
        return busService.getAllBuses();
    }

    @QueryMapping
    public Bus busById(@Argument Long id) {
        return busService.getBusById(id);
    }

    @QueryMapping
    public List<Route> allRoutes() {
        return routeService.getAllRoutes();
    }

    @QueryMapping
    public Route routeById(@Argument Long id) {
        return routeService.getRouteById(id);
    }

    // ==================== MUTATIONS (SOÁT VÉ & HỦY VÉ) ====================

    @MutationMapping
    public Ticket checkInTicket(@Argument Long ticketId, @Argument String staffName) {
        requireStaffUser();
        String resolvedStaff = resolveStaffName(staffName);
        return ticketService.checkInTicket(ticketId, resolvedStaff);
    }

    @MutationMapping
    public TicketService.QrScanResult scanAndCheckInQr(@Argument String qrContent,
                                                       @Argument Long expectedTripId,
                                                       @Argument Boolean autoCheckIn) {
        requireStaffUser();
        return ticketService.scanAndCheckInByQr(
                qrContent,
                expectedTripId,
                Boolean.TRUE.equals(autoCheckIn),
                resolveStaffName(null)
        );
    }

    @MutationMapping
    public Ticket cancelTicket(@Argument Long ticketId, @Argument String reason) {
        requireStaffUser();
        return ticketService.cancelTicket(ticketId, reason);
    }

    // Nhân viên/Admin xác nhận đã hoàn tiền thủ công cho khách (chuyển khoản/tiền mặt ngoài hệ thống)
    @MutationMapping
    public Ticket confirmRefund(@Argument Long ticketId, @Argument String refundNote) {
        User staff = requireStaffUser();
        String staffDisplay = (staff.getFullName() != null && !staff.getFullName().isBlank())
                ? staff.getFullName() : staff.getUsername();
        return ticketService.confirmRefund(ticketId, staffDisplay, refundNote);
    }

    // ==================== HELPER METHODS ====================

    // Chặn truy cập GraphQL trực tiếp (ví dụ qua /graphiql hoặc curl) nếu không đăng nhập
    // với vai trò Nhân viên/Admin
    private User requireStaffUser() {
        return currentUser.requireRole("EMPLOYEE", "ADMIN");
    }

    private String resolveStaffName(String staffNameArg) {
        if (staffNameArg != null && !staffNameArg.trim().isEmpty()) {
            return staffNameArg.trim();
        }
        User staff = currentUser.current().orElse(null);
        if (staff != null && staff.getFullName() != null) {
            return staff.getFullName();
        }
        return "Nhân viên điều hành";
    }

    private static final Map<String, String> CITY_ALIASES = Map.ofEntries(
            Map.entry("hcm", "ho chi minh"),
            Map.entry("tphcm", "ho chi minh"),
            Map.entry("sg", "ho chi minh"),
            Map.entry("saigon", "ho chi minh"),
            Map.entry("dl", "da lat"),
            Map.entry("dlat", "da lat"),
            Map.entry("nt", "nha trang"),
            Map.entry("ntrang", "nha trang"),
            Map.entry("hn", "ha noi"),
            Map.entry("hnoi", "ha noi"),
            Map.entry("dn", "da nang"),
            Map.entry("dnang", "da nang"),
            Map.entry("sp", "sapa"),
            Map.entry("vt", "vung tau"),
            Map.entry("ct", "can tho"),
            Map.entry("pt", "phan thiet"),
            Map.entry("qn", "quy nhon"),
            Map.entry("bmt", "buon ma thuot")
    );

    private boolean matchesKeyword(String source, String keyword) {
        if (source == null || keyword == null) return false;

        String cleanSource = normalizeText(source);
        String cleanKeyword = normalizeText(keyword);
        String compactKeyword = cleanKeyword.replace(" ", "");
        if (compactKeyword.isEmpty()) return false;

        // 1. Kiểm tra theo từ điển tên gọi / viết tắt đặc biệt
        String mappedKeyword = CITY_ALIASES.get(compactKeyword);
        if (mappedKeyword != null && cleanSource.contains(mappedKeyword)) {
            return true;
        }

        // 2. Khớp gần đúng (có dấu cách hoặc viết dính liền không dấu cách: "dalat", "sa pa")
        String compactSource = cleanSource.replace(" ", "");
        if (cleanSource.contains(cleanKeyword) || compactSource.contains(compactKeyword)) {
            return true;
        }

        // 3. Tự động khớp chữ cái đầu cho mọi tỉnh thành (từ 2 ký tự trở lên: "dl", "nt", "pr", "cm"...)
        if (compactKeyword.length() >= 2) {
            String sourceWithoutPrefix = cleanSource.replaceFirst("^(tp|thanh pho|tinh|thi xa)\\s+", "");
            String initialsFull = extractInitials(cleanSource);
            String initialsShort = extractInitials(sourceWithoutPrefix);
            return initialsFull.equals(compactKeyword) || initialsShort.equals(compactKeyword);
        }

        return false;
    }

    private String extractInitials(String text) {
        StringBuilder sb = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (!word.isEmpty()) {
                sb.append(word.charAt(0));
            }
        }
        return sb.toString();
    }

    private String normalizeText(String input) {
        String lower = input.trim().toLowerCase(Locale.ROOT)
                .replace("đ", "d")
                .replaceAll("[.,\\-]", " ")
                .replaceAll("\\s+", " ");
        String normalized = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}