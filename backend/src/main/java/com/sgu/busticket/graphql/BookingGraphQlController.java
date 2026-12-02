package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.TripReview;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.RouteService;
import com.sgu.busticket.service.PromotionService;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripReviewService;
import com.sgu.busticket.service.TripService;
import com.sgu.busticket.service.VnPayCallbackService;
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
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class BookingGraphQlController {

    public record BookingInput(String passengerName, String passengerPhone, String passengerEmail, List<String> seats,
                               String couponCode) {
    }

    public record RoundTripBookingInput(String passengerName, String passengerPhone, String passengerEmail,
                                        Long outboundTripId, List<String> outboundSeats,
                                        Long returnTripId, List<String> returnSeats,
                                        String couponCode) {
    }

    public record SeatLayout(List<String> rowA, List<String> rowB) {
    }

    public record RouteRatingView(Long routeId, double average, long count) {
    }

    public record PaymentOrder(String paymentRef, String status, Trip trip, List<Ticket> tickets,
                               String seatList, double subtotalAmount, double discountAmount,
                               double totalAmount, String couponCode, int remainingSeconds) {
    }

    public record PaymentResult(boolean success, String message, String paymentRef, List<String> ticketCodes) {
    }

    public record CancelTicketInput(String reason, String refundBankName, String refundAccountNumber,
                                    String refundAccountHolder, Integer expectedRefundPercentage) {
    }

    private static final String ORDER_NOT_FOUND = "Không tìm thấy đơn thanh toán!";

    private final TripService tripService;
    private final TicketService ticketService;
    private final RouteService routeService;
    private final TripReviewService tripReviewService;
    private final VnPayService vnPayService;
    private final VnPayCallbackService vnPayCallbackService;
    private final PromotionService promotionService;
    private final CurrentUser currentUser;
    private final Clock clock;

    public BookingGraphQlController(TripService tripService, TicketService ticketService, RouteService routeService,
                                    TripReviewService tripReviewService, VnPayService vnPayService,
                                    VnPayCallbackService vnPayCallbackService, PromotionService promotionService,
                                    CurrentUser currentUser, Clock clock) {
        this.tripService = tripService;
        this.ticketService = ticketService;
        this.routeService = routeService;
        this.tripReviewService = tripReviewService;
        this.vnPayService = vnPayService;
        this.vnPayCallbackService = vnPayCallbackService;
        this.promotionService = promotionService;
        this.currentUser = currentUser;
        this.clock = clock;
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

    @QueryMapping
    public PromotionService.DiscountQuote couponQuote(@Argument String code, @Argument double amount) {
        currentUser.requireLogin();
        return promotionService.quote(code, BigDecimal.valueOf(amount));
    }

    @QueryMapping
    public TicketService.CancelPreview previewCancelTicket(@Argument Long ticketId) {
        return ticketService.previewCancelTicketByCustomer(ticketId, currentUser.requireLogin().getId());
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
                input.passengerPhone(), email, input.seats(), input.couponCode());
        String paymentRef = tickets.get(0).getPaymentRef();
        return toOrder(paymentRef, tickets);
    }

    // Vé khứ hồi: đặt cả 2 chiều trong 1 giao dịch (chung 1 paymentRef) — thanh toán 1 lần cho cả đi lẫn về
    @MutationMapping
    public PaymentOrder bookRoundTripSeats(@Argument RoundTripBookingInput input) {
        User user = currentUser.requireLogin();
        Trip outboundTrip = tripService.getTripById(input.outboundTripId());
        Trip returnTrip = tripService.getTripById(input.returnTripId());
        if (outboundTrip == null || returnTrip == null) {
            throw new IllegalArgumentException("Không tìm thấy chuyến xe!");
        }
        if (outboundTrip.getId().equals(returnTrip.getId())) {
            throw new IllegalArgumentException("Chuyến về không được trùng với chuyến đi!");
        }
        if (outboundTrip.getDepartureTime() != null && returnTrip.getDepartureTime() != null) {
            if (returnTrip.getDepartureTime().toLocalDate().isBefore(outboundTrip.getDepartureTime().toLocalDate())) {
                throw new IllegalArgumentException("Ngày về phải lớn hơn hoặc bằng ngày đi!");
            }
            if (!returnTrip.getDepartureTime().isAfter(outboundTrip.getDepartureTime())) {
                throw new IllegalArgumentException("Giờ khởi hành chuyến về phải sau chuyến đi!");
            }
        }
        if (input.passengerName() == null || input.passengerName().isBlank()
                || input.passengerPhone() == null || input.passengerPhone().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên và số điện thoại hành khách!");
        }
        String email = (input.passengerEmail() != null && !input.passengerEmail().isBlank())
                ? input.passengerEmail().trim() : user.getEmail();
        List<Ticket> tickets = ticketService.bookRoundTripSeatsOnline(outboundTrip, returnTrip, user,
                input.passengerName(), input.passengerPhone(), email,
                input.outboundSeats(), input.returnSeats(), input.couponCode());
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
    public String createVnPayUrl(@Argument String paymentRef, @Argument String bankCode) {
        List<Ticket> tickets = ownedOrder(paymentRef);
        List<Ticket> pending = tickets.stream()
                .filter(t -> "PENDING_PAYMENT".equalsIgnoreCase(t.getStatus()))
                .toList();
        if (pending.isEmpty()) {
            throw new IllegalStateException("Đơn hàng này không còn ở trạng thái chờ thanh toán!");
        }
        Ticket firstPending = pending.get(0);
        if (firstPending.getPaymentExpiresAt() != null
                && LocalDateTime.now(clock).isAfter(firstPending.getPaymentExpiresAt())) {
            ticketService.cancelPendingPayment(paymentRef);
            throw new IllegalStateException("Đã hết 10 phút giữ ghế. Vui lòng chọn lại ghế!");
        }
        long amount = sumPrice(pending).longValue();
        return vnPayService.buildPaymentUrl(paymentRef, amount, "Thanh toan ve xe SGU Bus - Ma don " + paymentRef, null, bankCode);
    }

    // Trang kết quả ở frontend gửi nguyên query string VNPay trả về để xác minh chữ ký và kích hoạt vé
    @MutationMapping
    public PaymentResult vnpayReturn(@Argument String queryString) {
        Map<String, String> params = parseQuery(queryString);
        VnPayCallbackService.CallbackResult result = vnPayCallbackService.handleCallback(params);
        return new PaymentResult(result.success(), result.userMessage(), result.paymentRef(), result.ticketCodes());
    }

    @MutationMapping
    public Ticket cancelMyTicket(@Argument Long ticketId, @Argument CancelTicketInput input) {
        TicketService.CustomerCancelRequest req = input == null ? null
                : new TicketService.CustomerCancelRequest(
                input.reason(),
                input.refundBankName(),
                input.refundAccountNumber(),
                input.refundAccountHolder(),
                input.expectedRefundPercentage()
        );
        return ticketService.cancelTicketByCustomer(ticketId, currentUser.requireLogin().getId(), req);
    }

    @MutationMapping
    public TripReview submitReview(@Argument Long ticketId, @Argument int rating, @Argument String comment) {
        return tripReviewService.submitReview(ticketId, currentUser.requireLogin().getId(), rating, comment);
    }

    @MutationMapping
    public boolean resendTicketEmail(@Argument Long ticketId) {
        return ticketService.resendTicketEmail(ticketId, currentUser.requireLogin());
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
        List<Ticket> pending = tickets.stream()
                .filter(t -> "PENDING_PAYMENT".equalsIgnoreCase(t.getStatus()))
                .toList();
        List<Ticket> active = tickets.stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                .toList();
        List<Ticket> relevant = !pending.isEmpty() ? pending : (!active.isEmpty() ? active : tickets);

        Ticket first = relevant.get(0);
        String resolvedStatus = !pending.isEmpty()
                ? "PENDING_PAYMENT"
                : (!active.isEmpty() ? first.getStatus() : "CANCELLED");
        long remaining = (!pending.isEmpty() && first.getPaymentExpiresAt() != null)
                ? Math.max(0, Duration.between(LocalDateTime.now(clock), first.getPaymentExpiresAt()).getSeconds())
                : 0;
        String seatList = relevant.stream().map(Ticket::getSeatNumber).collect(Collectors.joining(", "));
        BigDecimal total = sumPrice(relevant);
        BigDecimal discount = relevant.stream().map(Ticket::getDiscountAmount)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal subtotal = total.add(discount);
        String couponCode = relevant.stream().map(Ticket::getCouponCode)
                .filter(code -> code != null && !code.isBlank()).findFirst().orElse(null);
        return new PaymentOrder(paymentRef, resolvedStatus, first.getTrip(), relevant, seatList,
                subtotal.doubleValue(), discount.doubleValue(), total.doubleValue(), couponCode, (int) remaining);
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
