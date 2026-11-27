package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.TripReview;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripReviewService;
import com.sgu.busticket.service.TripService;
import com.sgu.busticket.service.VnPayService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class BookingGraphQlController {

    public record BookingInput(String passengerName, String passengerPhone, String passengerEmail, List<String> seats) {
    }

    public record SeatLayout(List<String> rowA, List<String> rowB) {
    }

    public record RouteRatingView(Long routeId, double average, long count) {
    }

    public record PaymentOrder(String paymentRef, String status, Trip trip, List<Ticket> tickets,
                               String seatList, double totalAmount, int remainingSeconds) {
    }

    public record PaymentResult(boolean success, String message, String paymentRef, List<String> ticketCodes) {
    }

    private static final String ORDER_NOT_FOUND = "Không tìm thấy đơn thanh toán!";

    private final TripService tripService;
    private final TicketService ticketService;
    private final RouteService routeService;
    private final TripReviewService tripReviewService;
    private final VnPayService vnPayService;
    private final CurrentUser currentUser;

    public BookingGraphQlController(TripService tripService, TicketService ticketService, RouteService routeService,
                                    TripReviewService tripReviewService, VnPayService vnPayService,
                                    CurrentUser currentUser) {
        this.tripService = tripService;
        this.ticketService = ticketService;
        this.routeService = routeService;
        this.tripReviewService = tripReviewService;
        this.vnPayService = vnPayService;
        this.currentUser = currentUser;
    }

    // ==================== FIELD MAPPING ====================

    @SchemaMapping(typeName = "Trip", field = "seatLayout")
    public SeatLayout seatLayout(Trip trip) {
        int seatCount = (trip.getBus() != null && trip.getBus().getSeatCount() != null) ? trip.getBus().getSeatCount() : 40;
        Map<String, List<String>> layout = ticketService.generateSeatLayout(seatCount);
        return new SeatLayout(layout.get("rowA"), layout.get("rowB"));
    }

    @BatchMapping(typeName = "Ticket", field = "review")
    public Map<Ticket, TripReview> review(List<Ticket> tickets) {
        Map<Long, TripReview> reviews = tripReviewService.getReviewsByTicketIds(
                tickets.stream().map(Ticket::getId).toList());
        Map<Ticket, TripReview> result = new java.util.HashMap<>();
        for (Ticket ticket : tickets) {
            TripReview found = reviews.get(ticket.getId());
            if (found != null) {
                result.put(ticket, found);
            }
        }
        return result;
    }

    // ==================== QUERIES ====================

    @QueryMapping
    public List<RouteRatingView> routeRatings() {
        List<Long> routeIds = routeService.getAllRoutes().stream().map(Route::getId).toList();
        return tripReviewService.getAverageRatingByRouteIds(routeIds).entrySet().stream()
                .map(e -> new RouteRatingView(e.getKey(), e.getValue().average, e.getValue().count))
                .toList();
    }

    @QueryMapping
    public PaymentOrder paymentOrder(@Argument String paymentRef) {
        List<Ticket> tickets = ownedOrder(paymentRef);
        PaymentOrder order = toOrder(paymentRef, tickets);
        if ("PENDING_PAYMENT".equalsIgnoreCase(order.status()) && order.remainingSeconds() == 0) {
            ticketService.cancelPendingPayment(paymentRef);
            order = toOrder(paymentRef, ticketService.getTicketsByPaymentRef(paymentRef));
        }
        return order;
    }

    @QueryMapping
    public List<Ticket> myTickets() {
        return ticketService.getTicketsByUserId(currentUser.requireLogin().getId());
    }

    // ==================== MUTATIONS ====================

    // Tạo đơn giữ ghế 10 phút (PENDING_PAYMENT)
    @MutationMapping
    public PaymentOrder bookSeats(@Argument Long tripId, @Argument BookingInput input) {
        User user = currentUser.requireLogin();
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            throw new IllegalArgumentException("Không tìm thấy chuyến xe!");
        }
        if (input.passengerName() == null || input.passengerName().isBlank()
                || input.passengerPhone() == null || input.passengerPhone().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại hành khách!");
        }
        String email = (input.passengerEmail() != null && !input.passengerEmail().isBlank())
                ? input.passengerEmail().trim() : user.getEmail();
        List<Ticket> tickets = ticketService.bookSeatsOnline(trip, user, input.passengerName(),
                input.passengerPhone(), email, input.seats());
        String paymentRef = tickets.get(0).getPaymentRef();
        return toOrder(paymentRef, tickets);
    }

    @MutationMapping
    public boolean cancelPendingPayment(@Argument String paymentRef) {
        ownedOrder(paymentRef);
        ticketService.cancelPendingPayment(paymentRef);
        return true;
    }

    // URL chuyển sang cổng VNPay (sandbox thật hoặc cổng giả lập) kèm chữ ký HMAC-SHA512
    @MutationMapping
    public String createVnPayUrl(@Argument String paymentRef) {
        List<Ticket> tickets = ownedOrder(paymentRef);
        Ticket first = tickets.get(0);
        if (!"PENDING_PAYMENT".equalsIgnoreCase(first.getStatus())) {
            throw new IllegalStateException("Đơn hàng này không còn ở trạng thái chờ thanh toán!");
        }
        if (first.getPaymentExpiresAt() != null && LocalDateTime.now().isAfter(first.getPaymentExpiresAt())) {
            ticketService.cancelPendingPayment(paymentRef);
            throw new IllegalStateException("Đã hết 10 phút giữ ghế. Vui lòng chọn lại ghế!");
        }
        long amount = sumPrice(tickets).longValue();
        return vnPayService.buildPaymentUrl(paymentRef, amount, "Thanh toan ve xe SGU Bus - Ma don " + paymentRef, null);
    }

    // Trang kết quả ở frontend gửi nguyên query string VNPay trả về để xác minh chữ ký và kích hoạt vé
    @MutationMapping
    public PaymentResult vnpayReturn(@Argument String queryString) {
        Map<String, String> params = parseQuery(queryString);
        String paymentRef = params.get("vnp_TxnRef");

        if (!vnPayService.verifySignature(params)) {
            return new PaymentResult(false,
                    "Cảnh báo bảo mật: Chữ ký giao dịch (vnp_SecureHash) không hợp lệ! Giao dịch bị từ chối.", paymentRef, null);
        }

        String responseCode = params.get("vnp_ResponseCode");
        if (!"00".equals(responseCode)) {
            String reason = "51".equals(responseCode)
                    ? "Thanh toán thất bại (Mã 51): Tài khoản không đủ số dư. Bạn vẫn còn thời gian giữ ghế để thử lại."
                    : "Giao dịch đã bị hủy trên cổng thanh toán (Mã " + responseCode + ").";
            return new PaymentResult(false, reason, paymentRef, null);
        }

        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        long expectedVnpAmount = sumPrice(tickets).longValue() * 100;
        long returnedVnpAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "0"));
        if (tickets.isEmpty() || expectedVnpAmount != returnedVnpAmount) {
            return new PaymentResult(false, "Cảnh báo bảo mật: Số tiền thanh toán không khớp với đơn hàng!", paymentRef, null);
        }

        try {
            List<Ticket> paid = ticketService.confirmOnlinePayment(paymentRef, "VNPAY");
            List<String> codes = paid.stream().map(Ticket::getTicketCode).toList();
            return new PaymentResult(true, "Thanh toán tự động VNPay thành công (" + paid.size() + " vé: "
                    + String.join(", ", codes) + ")! Mã giao dịch: " + params.get("vnp_TransactionNo"), paymentRef, codes);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return new PaymentResult(false, ex.getMessage(), paymentRef, null);
        }
    }

    @MutationMapping
    public Ticket cancelMyTicket(@Argument Long ticketId) {
        Ticket cancelled = ticketService.cancelTicketByCustomer(ticketId, currentUser.requireLogin().getId());
        if (cancelled == null) {
            throw new IllegalStateException("Không thể hủy vé này (vé đã được check-in hoặc không hợp lệ).");
        }
        return cancelled;
    }

    @MutationMapping
    public TripReview submitReview(@Argument Long ticketId, @Argument int rating, @Argument String comment) {
        return tripReviewService.submitReview(ticketId, currentUser.requireLogin().getId(), rating, comment);
    }

    // ==================== HELPERS ====================

    // Chỉ chủ đơn mới xem/thao tác được paymentRef (chống đoán mã đơn của người khác)
    private List<Ticket> ownedOrder(String paymentRef) {
        User user = currentUser.requireLogin();
        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        if (tickets.isEmpty() || tickets.get(0).getUser() == null
                || !tickets.get(0).getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException(ORDER_NOT_FOUND);
        }
        return tickets;
    }

    private PaymentOrder toOrder(String paymentRef, List<Ticket> tickets) {
        Ticket first = tickets.get(0);
        long remaining = first.getPaymentExpiresAt() == null ? 0
                : Math.max(0, Duration.between(LocalDateTime.now(), first.getPaymentExpiresAt()).getSeconds());
        String seatList = tickets.stream().map(Ticket::getSeatNumber).collect(Collectors.joining(", "));
        return new PaymentOrder(paymentRef, first.getStatus(), first.getTrip(), tickets, seatList,
                sumPrice(tickets).doubleValue(), (int) remaining);
    }

    private BigDecimal sumPrice(List<Ticket> tickets) {
        return tickets.stream().map(Ticket::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Map<String, String> parseQuery(String queryString) {
        Map<String, String> params = new LinkedHashMap<>();
        String query = queryString == null ? "" : queryString.replaceFirst("^\\?", "");
        for (String pair : query.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            params.put(key, value);
        }
        return params;
    }
}
