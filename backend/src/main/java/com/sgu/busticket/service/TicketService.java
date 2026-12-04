package com.sgu.busticket.service;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.event.TicketEmailEvents.TicketCancelledEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketEmailSnapshot;
import com.sgu.busticket.event.TicketEmailEvents.TicketRefundedEvent;
import com.sgu.busticket.event.TicketEmailEvents.TicketsPaidEvent;
import com.sgu.busticket.repository.TicketRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private static final long HOURS_24_SECONDS = 24L * 3600L;
    private static final long HOURS_4_SECONDS = 4L * 3600L;
    private static final BigDecimal ZERO_VND = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final Pattern ACCOUNT_NUMBER_PATTERN = Pattern.compile("^[A-Za-z0-9]{6,30}$");

    public record CancelPreview(
            Long ticketId,
            String ticketCode,
            boolean canCancel,
            String blockReason,
            String paymentStatus,
            double hoursBeforeDeparture,
            BigDecimal originalPrice,
            int refundPercentage,
            int feePercentage,
            BigDecimal refundAmount,
            BigDecimal feeAmount,
            boolean requiresRefundAccount,
            String policySummary
    ) {
    }

    public record CustomerCancelRequest(
            String reason,
            String refundBankName,
            String refundAccountNumber,
            String refundAccountHolder,
            Integer expectedRefundPercentage
    ) {
    }

    public record QrScanResult(
            boolean valid,
            String code,
            String message,
            boolean autoCheckedIn,
            Ticket ticket
    ) {
    }

    private final TicketRepository ticketRepository;
    private final Clock clock;
    private final QrCodeService qrCodeService;
    private final EmailService emailService;
    private final ApplicationEventPublisher eventPublisher;
    private final PromotionService promotionService;

    public TicketService(TicketRepository ticketRepository,
                         Clock clock,
                         QrCodeService qrCodeService,
                         EmailService emailService,
                         ApplicationEventPublisher eventPublisher,
                         PromotionService promotionService) {
        this.ticketRepository = ticketRepository;
        this.clock = clock;
        this.qrCodeService = qrCodeService;
        this.emailService = emailService;
        this.eventPublisher = eventPublisher;
        this.promotionService = promotionService;
    }

    private LocalDateTime nowVn() {
        return LocalDateTime.now(clock);
    }

    public List<Ticket> getAllTickets() {
        return ticketRepository.findAllByOrderByBookingTimeDesc();
    }

    public List<Ticket> getTicketsByTripId(Long tripId) {
        return ticketRepository.findByTripIdOrderBySeatNumberAsc(tripId);
    }

    public List<Ticket> getTicketsByUserId(Long userId) {
        return ticketRepository.findByUserIdOrderByBookingTimeDesc(userId);
    }

    public List<Ticket> getTicketsByPaymentRef(String paymentRef) {
        return ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
    }

    public Optional<Ticket> getTicketByCode(String ticketCode) {
        return ticketRepository.findByTicketCodeIgnoreCase(ticketCode.trim());
    }

    public long countBookedSeats(Long tripId) {
        return ticketRepository.countByTripIdAndStatusNot(tripId, "CANCELLED");
    }

    public Map<Long, List<Ticket>> getTicketsGroupedByTripIds(Collection<Long> tripIds) {
        if (tripIds == null || tripIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return ticketRepository.findByTripIdInOrderBySeatNumberAsc(tripIds).stream()
                .collect(Collectors.groupingBy(t -> t.getTrip().getId()));
    }

    public Set<String> getBookedSeatNumbers(Long tripId) {
        return ticketRepository.findByTripIdOrderBySeatNumberAsc(tripId).stream()
                .filter(t -> !"CANCELLED".equalsIgnoreCase(t.getStatus()))
                .map(Ticket::getSeatNumber)
                .collect(Collectors.toSet());
    }

    public Map<String, List<String>> generateSeatLayout(int totalSeats) {
        int capacity = (totalSeats > 0) ? totalSeats : 40;
        int half = (int) Math.ceil(capacity / 2.0);

        List<String> rowA = new ArrayList<>();
        for (int i = 1; i <= half; i++) {
            rowA.add(String.format("A%02d", i));
        }

        List<String> rowB = new ArrayList<>();
        for (int i = 1; i <= (capacity - half); i++) {
            rowB.add(String.format("B%02d", i));
        }

        Map<String, List<String>> layout = new LinkedHashMap<>();
        layout.put("rowA", rowA);
        layout.put("rowB", rowB);
        return layout;
    }

    // 1. Đặt vé ONLINE: Khóa giữ ghế trong 10 phút ở trạng thái PENDING_PAYMENT (kèm giữ suất coupon nguyên tử nếu có)
    @Transactional
    public List<Ticket> bookSeatsOnline(Trip trip, User user, String passengerName,
                                        String passengerPhone, String passengerEmail,
                                        List<String> selectedSeats) {
        return bookSeatsOnline(trip, user, passengerName, passengerPhone, passengerEmail, selectedSeats, null);
    }

    @Transactional
    public List<Ticket> bookSeatsOnline(Trip trip, User user, String passengerName,
                                        String passengerPhone, String passengerEmail,
                                        List<String> selectedSeats, String couponCode) {
        LocalDateTime now = nowVn();
        requireUpcomingTrip(trip, now);
        String paymentRef = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return createBookedOrPendingOrder(List.of(new LegSelection(trip, selectedSeats)), user,
                passengerName, passengerPhone, passengerEmail, couponCode,
                "ONLINE", "PENDING_PAYMENT", "QR_BANK", "PENDING", paymentRef, now, now.plusMinutes(10), null);
    }

    // Vé khứ hồi: đặt CẢ 2 chiều trong 1 giao dịch (chung 1 paymentRef, chung 1 lần thanh toán VNPay, chung 1 mã khuyến mãi) —
    // nếu chiều về hết ghế giữa chừng thì rollback luôn chiều đi và suất coupon, không để sót vé giữ chỗ dở dang.
    @Transactional
    public List<Ticket> bookRoundTripSeatsOnline(Trip outboundTrip, Trip returnTrip, User user,
                                                  String passengerName, String passengerPhone, String passengerEmail,
                                                  List<String> outboundSeats, List<String> returnSeats) {
        return bookRoundTripSeatsOnline(outboundTrip, returnTrip, user, passengerName, passengerPhone,
                passengerEmail, outboundSeats, returnSeats, null);
    }

    @Transactional
    public List<Ticket> bookRoundTripSeatsOnline(Trip outboundTrip, Trip returnTrip, User user,
                                                  String passengerName, String passengerPhone, String passengerEmail,
                                                  List<String> outboundSeats, List<String> returnSeats,
                                                  String couponCode) {
        LocalDateTime now = nowVn();
        validateRoundTripOrder(outboundTrip, returnTrip, now);
        String paymentRef = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDateTime expiresAt = now.plusMinutes(10);
        return createBookedOrPendingOrder(
                List.of(new LegSelection(outboundTrip, outboundSeats), new LegSelection(returnTrip, returnSeats)),
                user, passengerName, passengerPhone, passengerEmail, couponCode,
                "ONLINE", "PENDING_PAYMENT", "QR_BANK", "PENDING", paymentRef, now, expiresAt, null);
    }

    private record LegSelection(Trip trip, List<String> seats) {
    }

    private record SeatItem(Trip trip, String seatCode, BigDecimal unitPrice) {
    }

    private void requireUpcomingTrip(Trip trip, LocalDateTime now) {
        if (trip == null) {
            throw new IllegalArgumentException("Không tìm thấy chuyến xe!");
        }
        if (trip.getDepartureTime() == null || !trip.getDepartureTime().isAfter(now)) {
            throw new IllegalArgumentException("Chuyến xe đã khởi hành, không thể đặt vé!");
        }
    }

    public void validateRoundTripOrder(Trip outboundTrip, Trip returnTrip, LocalDateTime now) {
        if (outboundTrip == null || returnTrip == null) {
            throw new IllegalArgumentException("Không tìm thấy chuyến xe!");
        }
        if (outboundTrip.getId() != null && outboundTrip.getId().equals(returnTrip.getId())) {
            throw new IllegalArgumentException("Chuyến về không được trùng với chuyến đi!");
        }
        requireUpcomingTrip(outboundTrip, now);
        requireUpcomingTrip(returnTrip, now);

        if (returnTrip.getDepartureTime().toLocalDate().isBefore(outboundTrip.getDepartureTime().toLocalDate())) {
            throw new IllegalArgumentException("Ngày về phải lớn hơn hoặc bằng ngày đi!");
        }
        LocalDateTime minReturnDeparture = outboundTrip.getArrivalTime() != null
                ? outboundTrip.getArrivalTime()
                : outboundTrip.getDepartureTime();
        if (!returnTrip.getDepartureTime().isAfter(minReturnDeparture)) {
            throw new IllegalArgumentException("Giờ khởi hành chuyến về phải sau giờ đến dự kiến của chuyến đi!");
        }

        Route outRoute = outboundTrip.getRoute();
        Route retRoute = returnTrip.getRoute();
        if (outRoute == null || retRoute == null
                || !sameEndpoint(outRoute.getDeparture(), retRoute.getDestination())
                || !sameEndpoint(outRoute.getDestination(), retRoute.getDeparture())) {
            throw new IllegalArgumentException("Tuyến chuyến về phải là chiều ngược lại hợp lệ của chuyến đi!");
        }
    }

    private boolean sameEndpoint(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private List<Ticket> createBookedOrPendingOrder(List<LegSelection> legs, User user,
                                                    String passengerName, String passengerPhone, String passengerEmail,
                                                    String couponCode, String channel, String ticketStatus,
                                                    String paymentMethod, String paymentStatus, String paymentRef,
                                                    LocalDateTime now, LocalDateTime expiresAt, LocalDateTime paidAt) {
        List<SeatItem> seatItems = new ArrayList<>();
        BigDecimal subtotal = ZERO_VND;
        for (LegSelection leg : legs) {
            if (leg.seats() == null || leg.seats().isEmpty()) {
                throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ghế trên sơ đồ!");
            }
            BigDecimal unitPrice = money(leg.trip().getPrice());
            for (String rawSeat : leg.seats()) {
                String cleanSeat = rawSeat.trim().toUpperCase(Locale.ROOT);
                seatItems.add(new SeatItem(leg.trip(), cleanSeat, unitPrice));
                subtotal = subtotal.add(unitPrice);
            }
        }

        // Khóa/giữ suất coupon nguyên tử ngay lúc tạo đơn để không bao giờ hết lượt sau khi thanh toán VNPay
        PromotionService.DiscountQuote quote = promotionService.reserveCoupon(couponCode, subtotal);
        BigDecimal allocatedDiscount = ZERO_VND;

        List<Ticket> createdTickets = new ArrayList<>(seatItems.size());
        boolean offline = "OFFLINE".equalsIgnoreCase(channel);
        for (int index = 0; index < seatItems.size(); index++) {
            SeatItem item = seatItems.get(index);
            if (ticketRepository.existsByTripIdAndSeatNumberAndStatusNot(item.trip().getId(), item.seatCode(), "CANCELLED")) {
                throw new IllegalStateException(offline
                        ? "Ghế " + item.seatCode() + " đã có người đặt. Vui lòng chọn ghế khác!"
                        : "Ghế " + item.seatCode() + " vừa có hành khách khác chọn/đặt. Vui lòng chọn ghế khác!");
            }

            BigDecimal seatDiscount = discountForSeat(quote, subtotal, item.unitPrice(), index, seatItems.size(), allocatedDiscount);
            allocatedDiscount = allocatedDiscount.add(seatDiscount);

            Ticket ticket = new Ticket();
            ticket.setTicketCode("SGU-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
            ticket.setUser(user);
            ticket.setTrip(item.trip());
            ticket.setPassengerName(passengerName.trim());
            ticket.setPassengerPhone(passengerPhone.trim());
            ticket.setPassengerEmail(passengerEmail != null ? passengerEmail.trim() : null);
            ticket.setSeatNumber(item.seatCode());
            ticket.setTotalPrice(item.unitPrice().subtract(seatDiscount));
            ticket.setCouponCode(quote.code());
            ticket.setDiscountAmount(seatDiscount);
            ticket.setStatus(ticketStatus);
            ticket.setBookingTime(now);
            ticket.setBookingChannel(channel);
            ticket.setPaymentMethod(paymentMethod);
            ticket.setPaymentStatus(paymentStatus);
            ticket.setPaymentRef(paymentRef);
            ticket.setPaymentExpiresAt(expiresAt);
            ticket.setPaidAt(paidAt);

            createdTickets.add(saveWithSeatLockGuard(ticket, item.seatCode()));
        }
        return createdTickets;
    }

    // 2. Xác nhận thanh toán Online thành công -> chuyển các vé đang PENDING_PAYMENT sang BOOKED & PAID (idempotent + hỗ trợ hủy lẻ ghế)
    @Transactional
    public List<Ticket> confirmOnlinePayment(String paymentRef, String paymentMethod) {
        return confirmOnlinePayment(paymentRef, paymentMethod, null, null);
    }

    @Transactional
    public List<Ticket> confirmOnlinePayment(String paymentRef, String paymentMethod,
                                             String gatewayTransactionNo, String gatewayBankCode) {
        List<Ticket> tickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
        if (tickets.isEmpty()) {
            throw new IllegalArgumentException("Không tìm thấy đơn thanh toán " + paymentRef);
        }

        List<Ticket> pendingTickets = tickets.stream()
                .filter(tk -> "PENDING_PAYMENT".equalsIgnoreCase(tk.getStatus()))
                .toList();
        List<Ticket> paidTickets = tickets.stream()
                .filter(tk -> "PAID".equalsIgnoreCase(tk.getPaymentStatus())
                        || "BOOKED".equalsIgnoreCase(tk.getStatus())
                        || "CHECKED_IN".equalsIgnoreCase(tk.getStatus()))
                .toList();

        // Idempotent: nếu IPN hoặc thao tác trước đã xác nhận đơn rồi thì trả lại danh sách vé đã thanh toán
        if (pendingTickets.isEmpty()) {
            if (!paidTickets.isEmpty()) {
                return paidTickets;
            }
            throw new IllegalStateException("Đơn thanh toán này đã bị hủy hoặc hết thời gian giữ ghế!");
        }

        LocalDateTime now = nowVn();
        for (Ticket tk : pendingTickets) {
            if (tk.getPaymentExpiresAt() != null && now.isAfter(tk.getPaymentExpiresAt())) {
                releaseTicketsAsExpired(pendingTickets, now);
                throw new IllegalStateException("Đơn thanh toán đã quá 10 phút giữ ghế. Vui lòng đặt lại!");
            }
        }

        String method = (paymentMethod != null && !paymentMethod.isBlank()) ? paymentMethod.trim().toUpperCase(Locale.ROOT) : "QR_BANK";
        String cleanTxNo = (gatewayTransactionNo != null && !gatewayTransactionNo.isBlank()) ? gatewayTransactionNo.trim() : null;
        String cleanBank = (gatewayBankCode != null && !gatewayBankCode.isBlank()) ? gatewayBankCode.trim().toUpperCase(Locale.ROOT) : null;

        List<Ticket> confirmed = new ArrayList<>();
        List<Ticket> newlyPaid = new ArrayList<>();
        for (Ticket tk : pendingTickets) {
            Ticket locked = ticketRepository.findByIdForUpdate(tk.getId()).orElse(tk);
            if ("PENDING_PAYMENT".equalsIgnoreCase(locked.getStatus())) {
                locked.setStatus("BOOKED");
                locked.setPaymentStatus("PAID");
                locked.setPaymentMethod(method);
                locked.setPaidAt(now);
                locked.setGatewayTransactionNo(cleanTxNo);
                locked.setGatewayBankCode(cleanBank);
                Ticket saved = ticketRepository.saveAndFlush(locked);
                confirmed.add(saved);
                newlyPaid.add(saved);
            } else if ("BOOKED".equalsIgnoreCase(locked.getStatus()) || "CHECKED_IN".equalsIgnoreCase(locked.getStatus())) {
                confirmed.add(locked);
            }
        }
        // Suất coupon đã được khóa nguyên tử ngay từ lúc bookSeatsOnline/bookRoundTripSeatsOnline,
        // tuyệt đối không gọi consume lại ở đây để không bao giờ rollback giao dịch sau khi khách đã thanh toán VNPay.
        publishTicketsPaidEvent(paymentRef, newlyPaid);
        return confirmed;
    }

    // 3. Khách chủ động hủy đơn đang chờ thanh toán để nhả ghế và hoàn lại suất coupon ngay
    @Transactional
    public void cancelPendingPayment(String paymentRef) {
        List<Ticket> tickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef).stream()
                .sorted(Comparator.comparing(Ticket::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        LocalDateTime now = nowVn();
        boolean transitioned = false;
        String couponCode = null;
        for (Ticket tk : tickets) {
            Ticket locked = tk.getId() != null ? ticketRepository.findByIdForUpdate(tk.getId()).orElse(tk) : tk;
            if ("PENDING_PAYMENT".equalsIgnoreCase(locked.getStatus())) {
                if (couponCode == null && locked.getCouponCode() != null && !locked.getCouponCode().isBlank()) {
                    couponCode = locked.getCouponCode();
                }
                locked.setStatus("CANCELLED");
                locked.setPaymentStatus("EXPIRED");
                locked.setRefundAmount(ZERO_VND);
                locked.setCancelReason("Khách hủy giao dịch trước khi thanh toán");
                locked.setCancelledAt(now);
                ticketRepository.saveAndFlush(locked);
                transitioned = true;
            }
        }
        if (transitioned && couponCode != null) {
            releaseCouponIfEntireUnpaidOrderCancelled(paymentRef, couponCode);
        }
    }

    // 4. Bán vé OFFLINE tại quầy (Nhân viên thu tiền trực tiếp -> PAID & BOOKED ngay)
    @Transactional
    public List<Ticket> bookSeatsOffline(Trip trip, String passengerName, String passengerPhone,
                                         String passengerEmail, List<String> selectedSeats,
                                         String paymentMethod) {
        return bookSeatsOffline(trip, passengerName, passengerPhone, passengerEmail, selectedSeats, paymentMethod, null);
    }

    @Transactional
    public List<Ticket> bookSeatsOffline(Trip trip, String passengerName, String passengerPhone,
                                         String passengerEmail, List<String> selectedSeats,
                                         String paymentMethod, String couponCode) {
        String paymentRef = "POS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        LocalDateTime now = nowVn();
        String method = (paymentMethod != null && !paymentMethod.isBlank()) ? paymentMethod.trim().toUpperCase(Locale.ROOT) : "CASH";
        List<Ticket> createdTickets = createBookedOrPendingOrder(
                List.of(new LegSelection(trip, selectedSeats)), null,
                passengerName, passengerPhone, passengerEmail, couponCode,
                "OFFLINE", "BOOKED", method, "PAID", paymentRef, now, null, now);
        publishTicketsPaidEvent(paymentRef, createdTickets);
        return createdTickets;
    }

    private BigDecimal discountForSeat(PromotionService.DiscountQuote quote, BigDecimal orderSubtotal,
                                       BigDecimal unitPrice, int index, int seatCount, BigDecimal allocated) {
        if (quote == null || quote.discountAmount() == null || quote.discountAmount().signum() <= 0
                || orderSubtotal == null || orderSubtotal.signum() <= 0) {
            return ZERO_VND;
        }
        BigDecimal remaining = quote.discountAmount().subtract(allocated).max(ZERO_VND);
        if (index == seatCount - 1) {
            return remaining.min(unitPrice);
        }
        BigDecimal proportional = quote.discountAmount()
                .multiply(unitPrice)
                .divide(orderSubtotal, 2, RoundingMode.DOWN);
        return proportional.min(unitPrice).min(remaining);
    }

    private BigDecimal money(BigDecimal amount) {
        return amount == null ? ZERO_VND : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private Ticket saveWithSeatLockGuard(Ticket ticket, String seatCode) {
        try {
            return ticketRepository.saveAndFlush(ticket);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Ghế " + seatCode + " vừa có hành khách khác đặt. Vui lòng chọn ghế khác!");
        }
    }

    // 5. Tự động quét mỗi 60 giây để nhả ghế và hoàn suất coupon cho các đơn quá hạn 10 phút
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void releaseExpiredPendingTickets() {
        LocalDateTime now = nowVn();
        List<Ticket> expired = ticketRepository.findByStatusAndPaymentExpiresAtBefore("PENDING_PAYMENT", now);
        if (!expired.isEmpty()) {
            releaseTicketsAsExpired(expired, now);
        }
    }

    private void releaseTicketsAsExpired(List<Ticket> tickets, LocalDateTime now) {
        List<Ticket> sorted = tickets.stream()
                .sorted(Comparator.comparing(Ticket::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        Map<String, String> transitionedRefsWithCoupon = new LinkedHashMap<>();
        for (Ticket tk : sorted) {
            Ticket locked = tk.getId() != null ? ticketRepository.findByIdForUpdate(tk.getId()).orElse(tk) : tk;
            if ("PENDING_PAYMENT".equalsIgnoreCase(locked.getStatus())) {
                if (locked.getPaymentRef() != null && locked.getCouponCode() != null && !locked.getCouponCode().isBlank()) {
                    transitionedRefsWithCoupon.putIfAbsent(locked.getPaymentRef(), locked.getCouponCode());
                }
                locked.setStatus("CANCELLED");
                locked.setPaymentStatus("EXPIRED");
                locked.setRefundAmount(ZERO_VND);
                locked.setCancelReason("Hết thời gian giữ ghế (10 phút)");
                locked.setCancelledAt(now);
                ticketRepository.saveAndFlush(locked);
            }
        }
        transitionedRefsWithCoupon.forEach(this::releaseCouponIfEntireUnpaidOrderCancelled);
    }

    private void releaseCouponIfEntireUnpaidOrderCancelled(String paymentRef, String couponCode) {
        if (paymentRef == null || paymentRef.isBlank() || couponCode == null || couponCode.isBlank()) {
            return;
        }
        List<Ticket> orderTickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
        if (orderTickets.isEmpty()) {
            return;
        }
        boolean anyActive = orderTickets.stream()
                .anyMatch(tk -> !"CANCELLED".equalsIgnoreCase(tk.getStatus()));
        if (anyActive) {
            return;
        }
        boolean anyEverPaid = orderTickets.stream()
                .anyMatch(tk -> tk.getPaidAt() != null
                        || "PAID".equalsIgnoreCase(tk.getPaymentStatus())
                        || "REFUND_PENDING".equalsIgnoreCase(tk.getPaymentStatus())
                        || "REFUNDED".equalsIgnoreCase(tk.getPaymentStatus()));
        if (anyEverPaid) {
            return;
        }
        promotionService.releaseCoupon(couponCode);
    }

    // 6. Xem trước chính sách hủy vé & mức hoàn dự kiến cho khách hàng (FR-001..FR-004, FR-007)
    @Transactional(readOnly = true)
    public CancelPreview previewCancelTicketByCustomer(Long ticketId, Long userId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .filter(t -> t.getUser() != null && t.getUser().getId().equals(userId))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé hợp lệ thuộc tài khoản của bạn!"));
        return evaluateCustomerCancelPreview(ticket, nowVn());
    }

    // 7. Khách hàng xác nhận tự hủy vé theo chính sách thời gian + validate 3 trường ngân hàng (FR-001..FR-008)
    @Transactional
    public Ticket cancelTicketByCustomer(Long ticketId, Long userId, CustomerCancelRequest request) {
        Ticket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .filter(t -> t.getUser() != null && t.getUser().getId().equals(userId))
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé hợp lệ thuộc tài khoản của bạn!"));

        LocalDateTime now = nowVn();
        CancelPreview preview = evaluateCustomerCancelPreview(ticket, now);
        if (!preview.canCancel()) {
            throw new IllegalStateException(preview.blockReason());
        }

        // Chống lệch bậc hoàn khi khách mở hộp thoại lâu qua mốc 24 giờ (FR-008)
        if (request != null && request.expectedRefundPercentage() != null
                && request.expectedRefundPercentage() > preview.refundPercentage()) {
            throw new IllegalStateException(
                    "Mức hoàn tiền đã thay đổi từ " + request.expectedRefundPercentage() + "% xuống "
                            + preview.refundPercentage() + "% do đã qua mốc thời gian quy định. "
                            + "Vui lòng kiểm tra lại số tiền hoàn mới và xác nhận lại!");
        }

        String cleanReason = validateOptionalText(
                request == null ? null : request.reason(),
                255,
                "Lý do hủy vé không được vượt quá 255 ký tự!",
                "Khách hàng chủ động hủy vé"
        );

        boolean wasUnpaidPending = "PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus()) && ticket.getPaidAt() == null;
        ticket.setStatus("CANCELLED");
        ticket.setCancelReason(cleanReason);
        ticket.setCancelledAt(now);

        if (preview.requiresRefundAccount()) {
            if (request == null) {
                throw new IllegalArgumentException("Vui lòng nhập đầy đủ Tên ngân hàng, Số tài khoản và Tên chủ tài khoản nhận hoàn tiền!");
            }
            String bankName = requireLength(request.refundBankName(), 2, 100,
                    "Tên ngân hàng nhận hoàn tiền phải từ 2 đến 100 ký tự!");
            String accountNumber = validateAccountNumber(request.refundAccountNumber());
            String accountHolder = requireLength(request.refundAccountHolder(), 2, 100,
                    "Tên chủ tài khoản nhận hoàn tiền phải từ 2 đến 100 ký tự!");

            ticket.setPaymentStatus("REFUND_PENDING");
            ticket.setRefundAmount(preview.refundAmount());
            ticket.setRefundBankName(bankName);
            ticket.setRefundAccountNumber(accountNumber);
            ticket.setRefundAccountHolder(accountHolder);
        } else {
            // Vé chưa thanh toán (PENDING): nhả ghế ngay, mức hoàn bằng 0, không chuyển REFUND_PENDING
            ticket.setRefundAmount(ZERO_VND);
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        if (wasUnpaidPending) {
            releaseCouponIfEntireUnpaidOrderCancelled(saved.getPaymentRef(), saved.getCouponCode());
        }
        publishTicketCancelledEvent(saved);
        return saved;
    }

    // 8. Nhân viên/Admin hủy vé vận hành (FR-017): chặn CHECKED_IN, cho hủy mọi mốc thời gian với mức hoàn tự động
    @Transactional
    public Ticket cancelTicket(Long ticketId) {
        return cancelTicket(ticketId, null);
    }

    @Transactional
    public Ticket cancelTicket(Long ticketId, String reason) {
        Ticket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));
        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã check-in (khách đã lên xe), không thể hủy!");
        }
        if ("CANCELLED".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã được hủy trước đó!");
        }

        String cleanReason = validateOptionalText(reason, 255,
                "Lý do hủy vé không được vượt quá 255 ký tự!",
                "Nhân viên/Admin hủy vé");

        LocalDateTime now = nowVn();
        boolean wasUnpaidPending = "PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus()) && ticket.getPaidAt() == null;
        ticket.setStatus("CANCELLED");
        ticket.setCancelReason(cleanReason);
        ticket.setCancelledAt(now);

        if ("PAID".equalsIgnoreCase(ticket.getPaymentStatus())) {
            long secondsUntilDeparture = secondsUntilDeparture(ticket, now);
            BigDecimal originalPrice = safePrice(ticket);
            if (secondsUntilDeparture >= HOURS_24_SECONDS) {
                ticket.setPaymentStatus("REFUND_PENDING");
                ticket.setRefundAmount(originalPrice);
            } else if (secondsUntilDeparture >= HOURS_4_SECONDS) {
                ticket.setPaymentStatus("REFUND_PENDING");
                ticket.setRefundAmount(calculateSeventyPercent(originalPrice));
            } else {
                // Dưới 4 giờ: cho phép hủy vận hành nhả ghế nhưng mức hoàn = 0 và không chuyển REFUND_PENDING (FR-017)
                ticket.setRefundAmount(ZERO_VND);
            }
        } else {
            ticket.setRefundAmount(ZERO_VND);
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        if (wasUnpaidPending) {
            releaseCouponIfEntireUnpaidOrderCancelled(saved.getPaymentRef(), saved.getCouponCode());
        }
        publishTicketCancelledEvent(saved);
        return saved;
    }

    // 9. Tra cứu danh sách vé hoàn tiền cho màn hình duyệt hoàn (EMPLOYEE & ADMIN) (FR-010, FR-011)
    @Transactional(readOnly = true)
    public List<Ticket> searchRefundTickets(String keyword, String paymentStatus) {
        String normalizedStatus = (paymentStatus == null || paymentStatus.isBlank())
                ? "REFUND_PENDING"
                : paymentStatus.trim().toUpperCase(Locale.ROOT);

        List<String> targetStatuses = switch (normalizedStatus) {
            case "REFUND_PENDING" -> List.of("REFUND_PENDING");
            case "REFUNDED" -> List.of("REFUNDED");
            case "ALL" -> List.of("REFUND_PENDING", "REFUNDED");
            default -> throw new IllegalArgumentException(
                    "Trạng thái hoàn tiền không hợp lệ (chỉ hỗ trợ REFUND_PENDING, REFUNDED hoặc ALL)!");
        };

        List<Ticket> tickets = new ArrayList<>(ticketRepository.findByPaymentStatusInOrderByCancelledAtDesc(targetStatuses));

        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim().toLowerCase(Locale.ROOT);
            tickets = tickets.stream()
                    .filter(t -> containsIgnoreCase(t.getTicketCode(), kw)
                            || containsIgnoreCase(t.getPassengerName(), kw)
                            || containsIgnoreCase(t.getPassengerPhone(), kw))
                    .collect(Collectors.toCollection(ArrayList::new));
        }

        if ("REFUNDED".equals(normalizedStatus)) {
            tickets.sort(Comparator
                    .comparing((Ticket t) -> t.getRefundedAt() != null ? t.getRefundedAt() : t.getCancelledAt(),
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Ticket::getId, Comparator.reverseOrder()));
        } else {
            tickets.sort(Comparator
                    .comparing(Ticket::getCancelledAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Ticket::getId, Comparator.reverseOrder()));
        }
        return tickets;
    }

    // 10. Nhân viên/Admin xác nhận đã hoàn tiền (FR-012, FR-013) kèm khóa bi quan chống duyệt trùng
    @Transactional
    public Ticket confirmRefund(Long ticketId) {
        return confirmRefund(ticketId, null, null);
    }

    @Transactional
    public Ticket confirmRefund(Long ticketId, String staffName, String refundNote) {
        Ticket ticket = ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));

        if ("REFUNDED".equalsIgnoreCase(ticket.getPaymentStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã được hoàn tiền trước đó!");
        }
        if (!"REFUND_PENDING".equalsIgnoreCase(ticket.getPaymentStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " không ở trạng thái chờ hoàn tiền!");
        }

        String cleanNote = validateOptionalText(refundNote, 255,
                "Ghi chú / mã giao dịch hoàn tiền không được vượt quá 255 ký tự!",
                null);
        String resolvedStaff = (staffName != null && !staffName.isBlank()) ? staffName.trim() : "Nhân viên điều hành";

        ticket.setPaymentStatus("REFUNDED");
        ticket.setRefundedAt(nowVn());
        ticket.setRefundedBy(resolvedStaff);
        ticket.setRefundNote(cleanNote);
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        publishTicketRefundedEvent(saved);
        return saved;
    }

    public List<Ticket> searchTickets(String keyword, String status) {
        List<Ticket> results;
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            results = ticketRepository
                    .findByTicketCodeContainingIgnoreCaseOrPassengerPhoneContainingOrPassengerNameContainingIgnoreCase(kw, kw, kw);
        } else {
            results = ticketRepository.findAllByOrderByBookingTimeDesc();
        }

        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status)) {
            results = results.stream()
                    .filter(t -> status.equalsIgnoreCase(t.getStatus()))
                    .collect(Collectors.toList());
        }
        return results;
    }

    // Khóa bi quan theo dòng vé để 2 nhân viên cùng soát 1 vé không ghi đè nhau; mọi trạng thái không hợp lệ đều báo lỗi rõ ràng
    @Transactional
    public Ticket checkInTicket(Long ticketId, String staffName) {
        Ticket ticket = ticketId == null ? null : ticketRepository.findByIdForUpdate(ticketId).orElse(null);
        if (ticket == null) {
            throw new IllegalArgumentException("Không tìm thấy vé #" + ticketId + "!");
        }
        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            String by = (ticket.getCheckedInBy() != null && !ticket.getCheckedInBy().isBlank())
                    ? " (đã soát bởi: " + ticket.getCheckedInBy() + ")" : "";
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã check-in trước đó" + by + ", không thể soát lại!");
        }
        if ("CANCELLED".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " đã bị hủy, không thể check-in!");
        }
        if ("PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus()) || !"PAID".equalsIgnoreCase(ticket.getPaymentStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " chưa thanh toán, không thể check-in!");
        }
        if (!"BOOKED".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Vé " + ticket.getTicketCode() + " không ở trạng thái hợp lệ để check-in!");
        }
        ticket.setStatus("CHECKED_IN");
        ticket.setCheckedInBy(staffName);
        return ticketRepository.saveAndFlush(ticket);
    }

    public void saveTicket(Ticket ticket) {
        ticketRepository.save(ticket);
    }

    // 11. Tra cứu & Soát vé bằng Camera QR (FR-011..FR-015)
    @Transactional(readOnly = true)
    public QrScanResult lookupTicketByQr(String qrContent, Long expectedTripId) {
        String code = qrCodeService.extractTicketCode(qrContent);
        if (code == null) {
            return new QrScanResult(false, "NOT_FOUND", "Không tìm thấy vé tương ứng với mã vừa quét!", false, null);
        }
        Optional<Ticket> found = ticketRepository.findByTicketCodeIgnoreCase(code);
        if (found.isEmpty()) {
            return new QrScanResult(false, "NOT_FOUND", "Không tìm thấy vé với mã " + code + "!", false, null);
        }
        return evaluateQrScanTicket(found.get(), expectedTripId);
    }

    @Transactional
    public QrScanResult scanAndCheckInByQr(String qrContent, Long expectedTripId, boolean autoCheckIn, String staffName) {
        String code = qrCodeService.extractTicketCode(qrContent);
        if (code == null) {
            return new QrScanResult(false, "NOT_FOUND", "Không tìm thấy vé tương ứng với mã vừa quét!", false, null);
        }
        Optional<Ticket> found = ticketRepository.findByTicketCodeIgnoreCase(code);
        if (found.isEmpty()) {
            return new QrScanResult(false, "NOT_FOUND", "Không tìm thấy vé với mã " + code + "!", false, null);
        }

        Ticket ticket = autoCheckIn
                ? ticketRepository.findByIdForUpdate(found.get().getId()).orElse(found.get())
                : found.get();

        QrScanResult eval = evaluateQrScanTicket(ticket, expectedTripId);
        if (!eval.valid() || !autoCheckIn) {
            return eval;
        }

        String resolvedStaff = (staffName != null && !staffName.isBlank()) ? staffName.trim() : "Nhân viên điều hành";
        ticket.setStatus("CHECKED_IN");
        ticket.setCheckedInBy(resolvedStaff);
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        return new QrScanResult(true, "CHECKED_IN_OK",
                "Đã xác nhận lên xe thành công cho vé " + saved.getTicketCode() + " (Ghế " + saved.getSeatNumber() + ")!",
                true, saved);
    }

    // 12. Gửi lại email vé điện tử kèm giới hạn 60 giây (FR-020)
    @Transactional(readOnly = true)
    public boolean resendTicketEmail(Long ticketId, User requester) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));

        boolean isStaff = requester != null
                && ("EMPLOYEE".equalsIgnoreCase(requester.getRole()) || "ADMIN".equalsIgnoreCase(requester.getRole()));
        boolean isOwner = requester != null && ticket.getUser() != null
                && ticket.getUser().getId().equals(requester.getId());
        if (!isStaff && !isOwner) {
            throw new SecurityException("Bạn không có quyền gửi lại email cho vé này!");
        }

        if (!qrCodeService.isQrEligible(ticket)) {
            throw new IllegalStateException("Chỉ có thể gửi lại email cho vé đã thanh toán và còn hiệu lực!");
        }

        String email = resolveRecipientEmail(ticket);
        if (!emailService.isValidEmail(email)) {
            throw new IllegalArgumentException("Vé này chưa có địa chỉ email hợp lệ để gửi!");
        }

        emailService.checkAndRecordResendCooldown(ticket.getId());
        eventPublisher.publishEvent(new TicketsPaidEvent(
                email, ticket.getPaymentRef(), List.of(TicketEmailSnapshot.from(ticket))
        ));
        return true;
    }

    private QrScanResult evaluateQrScanTicket(Ticket ticket, Long expectedTripId) {
        if ("CANCELLED".equalsIgnoreCase(ticket.getStatus())) {
            return new QrScanResult(false, "CANCELLED",
                    "Vé " + ticket.getTicketCode() + " đã bị hủy, không thể lên xe!", false, ticket);
        }
        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            String by = (ticket.getCheckedInBy() != null && !ticket.getCheckedInBy().isBlank())
                    ? " (đã soát bởi: " + ticket.getCheckedInBy() + ")" : "";
            return new QrScanResult(false, "ALREADY_CHECKED_IN",
                    "Vé " + ticket.getTicketCode() + " đã lên xe trước đó" + by + "!", false, ticket);
        }
        if ("PENDING_PAYMENT".equalsIgnoreCase(ticket.getStatus())
                || !"PAID".equalsIgnoreCase(ticket.getPaymentStatus())) {
            return new QrScanResult(false, "UNPAID",
                    "Vé " + ticket.getTicketCode() + " chưa thanh toán, không thể lên xe!", false, ticket);
        }
        if (expectedTripId != null && (ticket.getTrip() == null || !expectedTripId.equals(ticket.getTrip().getId()))) {
            return new QrScanResult(false, "WRONG_TRIP",
                    "Vé " + ticket.getTicketCode() + " thuộc chuyến xe khác với chuyến đang chọn soát!", false, ticket);
        }
        return new QrScanResult(true, "VALID",
                "Vé hợp lệ! Sẵn sàng xác nhận lên xe (Ghế " + ticket.getSeatNumber() + ").", false, ticket);
    }

    private void publishTicketsPaidEvent(String paymentRef, List<Ticket> tickets) {
        if (tickets == null || tickets.isEmpty()) {
            return;
        }
        String email = resolveRecipientEmail(tickets.get(0));
        boolean hasRegisteredUser = tickets.stream().anyMatch(tk -> tk.getUser() != null);
        if (!emailService.isValidEmail(email) && !hasRegisteredUser) {
            return;
        }
        List<TicketEmailSnapshot> snapshots = tickets.stream().map(TicketEmailSnapshot::from).toList();
        eventPublisher.publishEvent(new TicketsPaidEvent(email, paymentRef, snapshots));
    }

    private void publishTicketCancelledEvent(Ticket ticket) {
        if (ticket == null) {
            return;
        }
        String email = resolveRecipientEmail(ticket);
        if (!emailService.isValidEmail(email) && ticket.getUser() == null) {
            return;
        }
        eventPublisher.publishEvent(new TicketCancelledEvent(email, TicketEmailSnapshot.from(ticket)));
    }

    private void publishTicketRefundedEvent(Ticket ticket) {
        if (ticket == null) {
            return;
        }
        String email = resolveRecipientEmail(ticket);
        if (!emailService.isValidEmail(email) && ticket.getUser() == null) {
            return;
        }
        eventPublisher.publishEvent(new TicketRefundedEvent(email, TicketEmailSnapshot.from(ticket)));
    }

    private String resolveRecipientEmail(Ticket ticket) {
        if (ticket == null) {
            return null;
        }
        if (emailService.isValidEmail(ticket.getPassengerEmail())) {
            return ticket.getPassengerEmail().trim();
        }
        if (ticket.getUser() != null && emailService.isValidEmail(ticket.getUser().getEmail())) {
            return ticket.getUser().getEmail().trim();
        }
        return null;
    }

    // ==================== HELPERS CHÍNH SÁCH & VALIDATE ====================

    private CancelPreview evaluateCustomerCancelPreview(Ticket ticket, LocalDateTime now) {
        BigDecimal originalPrice = safePrice(ticket);
        String payStatus = ticket.getPaymentStatus() == null ? "PENDING" : ticket.getPaymentStatus().toUpperCase(Locale.ROOT);
        long secondsUntilDeparture = secondsUntilDeparture(ticket, now);
        double hoursRemaining = Math.round((secondsUntilDeparture / 3600.0) * 100.0) / 100.0;

        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            return blockedPreview(ticket, payStatus, hoursRemaining, originalPrice,
                    "Vé đã được soát vé/lên xe (CHECKED_IN), không thể tự hủy!");
        }
        if ("CANCELLED".equalsIgnoreCase(ticket.getStatus())) {
            return blockedPreview(ticket, payStatus, hoursRemaining, originalPrice,
                    "Vé này đã được hủy trước đó!");
        }
        if (secondsUntilDeparture <= 0) {
            return blockedPreview(ticket, payStatus, hoursRemaining, originalPrice,
                    "Chuyến xe đã khởi hành, không thể tự hủy vé!");
        }
        if (secondsUntilDeparture < HOURS_4_SECONDS) {
            return blockedPreview(ticket, payStatus, hoursRemaining, originalPrice,
                    "Không thể tự hủy vé khi còn dưới 4 giờ trước giờ khởi hành!");
        }

        if ("PAID".equalsIgnoreCase(payStatus)) {
            if (secondsUntilDeparture >= HOURS_24_SECONDS) {
                return new CancelPreview(
                        ticket.getId(), ticket.getTicketCode(), true, null, payStatus, hoursRemaining,
                        originalPrice, 100, 0, originalPrice, ZERO_VND,
                        originalPrice.compareTo(BigDecimal.ZERO) > 0,
                        "Hủy trước từ 24 giờ trở lên: hoàn 100% giá vé (phí hủy 0%)."
                );
            }
            BigDecimal refund = calculateSeventyPercent(originalPrice);
            BigDecimal fee = originalPrice.subtract(refund).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            return new CancelPreview(
                    ticket.getId(), ticket.getTicketCode(), true, null, payStatus, hoursRemaining,
                    originalPrice, 70, 30, refund, fee,
                    refund.compareTo(BigDecimal.ZERO) > 0,
                    "Hủy trước từ 4 đến dưới 24 giờ: hoàn 70% giá vé (phí hủy 30%)."
            );
        }

        return new CancelPreview(
                ticket.getId(), ticket.getTicketCode(), true, null, payStatus, hoursRemaining,
                originalPrice, 0, 0, ZERO_VND, ZERO_VND, false,
                "Vé chưa thanh toán: ghế sẽ được nhả ngay lập tức, mức hoàn bằng 0 đ."
        );
    }

    private CancelPreview blockedPreview(Ticket ticket, String payStatus, double hoursRemaining,
                                         BigDecimal originalPrice, String blockReason) {
        return new CancelPreview(
                ticket.getId(), ticket.getTicketCode(), false, blockReason, payStatus, hoursRemaining,
                originalPrice, 0, 0, ZERO_VND, ZERO_VND, false, blockReason
        );
    }

    private long secondsUntilDeparture(Ticket ticket, LocalDateTime now) {
        if (ticket.getTrip() == null || ticket.getTrip().getDepartureTime() == null) {
            return -1L;
        }
        return Duration.between(now, ticket.getTrip().getDepartureTime()).getSeconds();
    }

    private BigDecimal safePrice(Ticket ticket) {
        return ticket.getTotalPrice() == null
                ? ZERO_VND
                : ticket.getTotalPrice().setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateSeventyPercent(BigDecimal originalPrice) {
        return originalPrice.multiply(BigDecimal.valueOf(70))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String requireLength(String value, int min, int max, String errorMessage) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new IllegalArgumentException(errorMessage);
        }
        return trimmed;
    }

    private String validateAccountNumber(String raw) {
        String cleaned = raw == null ? "" : raw.trim().replaceAll("\\s+", "");
        if (!ACCOUNT_NUMBER_PATTERN.matcher(cleaned).matches()) {
            throw new IllegalArgumentException("Số tài khoản nhận hoàn tiền phải gồm 6 đến 30 ký tự chữ hoặc số!");
        }
        return cleaned;
    }

    private String validateOptionalText(String raw, int maxLen, String tooLongMessage, String defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return defaultValue;
        }
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException(tooLongMessage);
        }
        return trimmed;
    }

    private boolean containsIgnoreCase(String value, String lowerKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }
}
