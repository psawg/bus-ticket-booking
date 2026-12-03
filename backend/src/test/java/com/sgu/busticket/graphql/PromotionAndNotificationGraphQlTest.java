package com.sgu.busticket.graphql;

import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Promotion;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.PromotionRepository;
import com.sgu.busticket.repository.TicketRepository;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.service.NotificationService;
import com.sgu.busticket.service.VnPayService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class PromotionAndNotificationGraphQlTest extends GraphQlTestSupport {

    private static final String PROMOTIONS_QUERY = """
            query {
              promotions {
                id code name description discountType discountValue minOrderAmount maxDiscountAmount
                startsAt endsAt usageLimit usedCount active
              }
            }
            """;

    private static final String SAVE_PROMOTION = """
            mutation($in: PromotionInput!) {
              savePromotion(input: $in) {
                id code name discountType discountValue minOrderAmount maxDiscountAmount usageLimit usedCount active
              }
            }
            """;

    private static final String DELETE_PROMOTION = "mutation($id: ID!) { deletePromotion(id: $id) }";

    private static final String COUPON_QUOTE = """
            query($code: String!, $amount: Float!) {
              couponQuote(code: $code, amount: $amount) {
                code subtotal discountAmount totalAmount message
              }
            }
            """;

    private static final String BOOK = """
            mutation($tripId: ID!, $in: BookingInput!) {
              bookSeats(tripId: $tripId, input: $in) {
                paymentRef status subtotalAmount discountAmount totalAmount couponCode
                tickets { id seatNumber totalPrice discountAmount couponCode }
              }
            }
            """;

    private static final String BOOK_ROUND_TRIP = """
            mutation($in: RoundTripBookingInput!) {
              bookRoundTripSeats(input: $in) {
                paymentRef status subtotalAmount discountAmount totalAmount couponCode
                tickets { id seatNumber totalPrice discountAmount couponCode trip { id } }
              }
            }
            """;

    private static final String NOTIFICATIONS_QUERY = """
            query {
              notifications {
                unreadCount
                items { id type title message link read }
              }
            }
            """;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private VnPayService vnPayService;

    private LocalDateTime nowVn() {
        return LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
    }

    private String newCustomerToken(String prefix) {
        return registerCustomer(prefix + "_" + UUID.randomUUID().toString().substring(0, 6), "matkhau1");
    }

    private String signedReturnQuery(String paymentRef, long amountVnd) {
        String url = vnPayService.buildSignedReturnUrl(paymentRef, String.valueOf(amountVnd * 100),
                "Thanh toan ve xe", "00", "NCB");
        return url.substring(url.indexOf('?') + 1);
    }

    private Map<String, Object> promoInput(Long id, String code, String name, String type, double value,
                                           double minOrder, Double maxDiscount, Integer usageLimit,
                                           String startsAt, String endsAt, Boolean active) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (id != null) map.put("id", id);
        map.put("code", code);
        map.put("name", name);
        map.put("description", "Mô tả " + code);
        map.put("discountType", type);
        map.put("discountValue", value);
        map.put("minOrderAmount", minOrder);
        if (maxDiscount != null) map.put("maxDiscountAmount", maxDiscount);
        if (usageLimit != null) map.put("usageLimit", usageLimit);
        if (startsAt != null) map.put("startsAt", startsAt);
        if (endsAt != null) map.put("endsAt", endsAt);
        map.put("active", active);
        return map;
    }

    @Test
    void promotions_enforcesAdminRbac_andSeedsWelcome10() {
        String customerToken = tokenFor("khachhang");
        String employeeToken = tokenFor("nhanvien");
        String adminToken = tokenFor("admin");

        graphQl(null).document(PROMOTIONS_QUERY).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);
        graphQl(customerToken).document(PROMOTIONS_QUERY).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
        graphQl(employeeToken).document(PROMOTIONS_QUERY).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        Map<String, Object> input = promoInput(null, "RBACTEST", "RBAC", "FIXED", 10000, 0, null, null, null, null, true);
        graphQl(customerToken).document(SAVE_PROMOTION).variable("in", input).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
        graphQl(employeeToken).document(SAVE_PROMOTION).variable("in", input).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        List<String> codes = graphQl(adminToken).document("query { promotions { code } }").execute()
                .path("promotions[*].code").entityList(String.class).get();
        assertThat(codes).contains("WELCOME10");
    }

    @Test
    void savePromotion_createsUpdatesExistingById_andRejectsDuplicateNewCode() {
        String adminToken = tokenFor("admin");
        String code = "EDIT" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        String createdId = graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(null, code, "Khuyến mãi gốc", "PERCENT", 15, 100000, 40000.0, 10, null, null, true))
                .execute()
                .path("savePromotion.code").entity(String.class).isEqualTo(code)
                .path("savePromotion.discountValue").entity(Double.class).isEqualTo(15.0)
                .path("savePromotion.id").entity(String.class).get();

        // Cập nhật lại chính chương trình vừa tạo (giữ nguyên code, truyền đúng id) -> không báo trùng mã
        graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(Long.valueOf(createdId), code, "Khuyến mãi đã sửa", "PERCENT", 25, 150000, 75000.0, 20, null, null, true))
                .execute()
                .path("savePromotion.id").entity(String.class).isEqualTo(createdId)
                .path("savePromotion.name").entity(String.class).isEqualTo("Khuyến mãi đã sửa")
                .path("savePromotion.discountValue").entity(Double.class).isEqualTo(25.0)
                .path("savePromotion.maxDiscountAmount").entity(Double.class).isEqualTo(75000.0)
                .path("savePromotion.usageLimit").entity(Integer.class).isEqualTo(20);

        // Tạo mới (id = null) trùng mã -> phải từ chối BAD_REQUEST
        graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(null, code.toLowerCase(), "Bản trùng", "FIXED", 20000, 0, null, null, null, null, true))
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST && e.getMessage().contains("đã tồn tại"));

        graphQl(adminToken).document(DELETE_PROMOTION).variable("id", createdId).execute()
                .path("deletePromotion").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void couponQuote_validatesCapMinOrderInactiveAndScheduleWindow() {
        String adminToken = tokenFor("admin");
        String customerToken = tokenFor("khachhang");
        String code = "QUOTE" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        String promoId = graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(null, code, "Giảm 20% tối đa 50k", "PERCENT", 20, 200000, 50000.0, 5,
                        nowVn().minusHours(1).withNano(0).toString(), nowVn().plusDays(2).withNano(0).toString(), true))
                .execute().path("savePromotion.id").entity(String.class).get();

        // Đơn 500,000 -> 20% là 100,000 nhưng bị trần 50,000 -> còn 450,000
        graphQl(customerToken).document(COUPON_QUOTE).variable("code", code).variable("amount", 500000.0).execute()
                .path("couponQuote.discountAmount").entity(Double.class).isEqualTo(50000.0)
                .path("couponQuote.totalAmount").entity(Double.class).isEqualTo(450000.0);

        // Chưa đạt đơn tối thiểu 200,000
        graphQl(customerToken).document(COUPON_QUOTE).variable("code", code).variable("amount", 150000.0).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST && e.getMessage().contains("tối thiểu"));

        // Tắt active -> từ chối
        graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(Long.valueOf(promoId), code, "Tắt", "PERCENT", 20, 200000, 50000.0, 5, null, null, false))
                .execute().path("savePromotion.active").entity(Boolean.class).isEqualTo(false);
        graphQl(customerToken).document(COUPON_QUOTE).variable("code", code).variable("amount", 300000.0).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST && e.getMessage().contains("không hoạt động"));
    }

    @Test
    void couponLifecycle_reservesOnBook_releasesOnCancelAndExpiry_andNeverRollsBackPaidVnPay() {
        String adminToken = tokenFor("admin");
        String customer1 = newCustomerToken("c1");
        String customer2 = newCustomerToken("c2");
        String code = "SAFE" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        String promoId = graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(null, code, "1 lượt duy nhất", "FIXED", 50000, 100000, null, 1, null, null, true))
                .execute().path("savePromotion.id").entity(String.class).get();

        Trip trip = createTripAt(nowVn().plusHours(36), new BigDecimal("250000"));

        // 1) Customer 1 giữ ghế A01 kèm mã 1 lượt -> suất được khóa ngay lập tức (usedCount = 1)
        String ref1 = graphQl(customer1).document(BOOK).variable("tripId", trip.getId())
                .variable("in", Map.of("passengerName", "Khách 1", "passengerPhone", "0901111111",
                        "passengerEmail", "c1@mail.com", "seats", List.of("A01"), "couponCode", code))
                .execute()
                .path("bookSeats.totalAmount").entity(Double.class).isEqualTo(200000.0)
                .path("bookSeats.discountAmount").entity(Double.class).isEqualTo(50000.0)
                .path("bookSeats.paymentRef").entity(String.class).get();

        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(1);

        // 2) Customer 2 cố đặt ghế A02 với cùng mã 1 lượt -> bị chặn NGAY ở bước bookSeats (trước khi sang VNPay)
        graphQl(customer2).document(BOOK).variable("tripId", trip.getId())
                .variable("in", Map.of("passengerName", "Khách 2", "passengerPhone", "0902222222",
                        "passengerEmail", "c2@mail.com", "seats", List.of("A02"), "couponCode", code))
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST && e.getMessage().contains("hết lượt"));

        // 3) Customer 1 hủy đơn chờ thanh toán -> suất mã tự động hoàn lại về 0
        graphQl(customer1).document("mutation($r: String!) { cancelPendingPayment(paymentRef: $r) }")
                .variable("r", ref1).execute()
                .path("cancelPendingPayment").entity(Boolean.class).isEqualTo(true);
        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(0);

        // 4) Customer 2 giờ đặt được với mã này, sau đó để quá hạn 10 phút -> job tự động nhả cả ghế lẫn suất mã về 0
        String ref2 = graphQl(customer2).document(BOOK).variable("tripId", trip.getId())
                .variable("in", Map.of("passengerName", "Khách 2", "passengerPhone", "0902222222",
                        "passengerEmail", "c2@mail.com", "seats", List.of("A02"), "couponCode", code))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();
        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(1);

        List<Ticket> ref2Tickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(ref2);
        ref2Tickets.forEach(t -> t.setPaymentExpiresAt(nowVn().minusMinutes(1)));
        ticketRepository.saveAllAndFlush(ref2Tickets);
        ticketService.releaseExpiredPendingTickets();
        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(0);

        // 5) Customer 1 đặt lại thành công (usedCount = 1), và trong lúc khách đang ở cổng VNPay thì Admin tắt mã (active = false).
        // Callback vnpayReturn VẪN PHẢI xác nhận vé thành công (tuyệt đối không rollback tiền của khách!).
        String ref3 = graphQl(customer1).document(BOOK).variable("tripId", trip.getId())
                .variable("in", Map.of("passengerName", "Khách 1", "passengerPhone", "0901111111",
                        "passengerEmail", "c1@mail.com", "seats", List.of("A03"), "couponCode", code))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();

        graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(Long.valueOf(promoId), code, "Admin tắt giữa chừng", "FIXED", 50000, 100000, null, 1, null, null, false))
                .execute();

        graphQl(customer1).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success ticketCodes } }")
                .variable("q", signedReturnQuery(ref3, 200000))
                .execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true)
                .path("vnpayReturn.ticketCodes").entityList(String.class).hasSize(1);

        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(1);
    }

    @Test
    void concurrentCouponReservation_strictlyRespectsUsageLimit() throws Exception {
        String code = "RACE" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Promotion promo = new Promotion();
        promo.setCode(code);
        promo.setName("Đua 2 suất");
        promo.setDiscountType("FIXED");
        promo.setDiscountValue(new BigDecimal("30000"));
        promo.setMinOrderAmount(new BigDecimal("100000"));
        promo.setUsageLimit(2);
        promo.setActive(true);
        promotionRepository.saveAndFlush(promo);

        Trip trip = createTripAt(nowVn().plusDays(2), new BigDecimal("250000"));
        int threads = 6;
        List<User> users = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String uname = "race_" + i + "_" + UUID.randomUUID().toString().substring(0, 5);
            registerCustomer(uname, "matkhau1");
            users.add(userRepository.findByUsername(uname).orElseThrow());
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    ticketService.bookSeatsOnline(trip, users.get(idx), "Khách " + idx, "090900000" + idx,
                            users.get(idx).getEmail(), List.of(String.format("A%02d", idx + 1)), code);
                    winners.incrementAndGet();
                } catch (IllegalArgumentException | IllegalStateException ex) {
                    rejected.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertThat(winners.get()).isEqualTo(2);
        assertThat(rejected.get()).isEqualTo(threads - 2);
        assertThat(promotionRepository.findByCodeIgnoreCase(code).orElseThrow().getUsedCount()).isEqualTo(2);
    }

    @Test
    void bookRoundTripSeats_withCoupon_allocatesDiscountProportionallyAndRefundsDiscountedPrice() {
        String adminToken = tokenFor("admin");
        String customerToken = newCustomerToken("rtcoupon");
        String code = "RT" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        // Yêu cầu đơn tối thiểu 400,000 (1 chiều lẻ không đủ, gộp khứ hồi 200k + 300k = 500k mới đủ!), giảm 20% = 100,000
        graphQl(adminToken).document(SAVE_PROMOTION)
                .variable("in", promoInput(null, code, "Khứ hồi 20%", "PERCENT", 20, 400000, 150000.0, 10, null, null, true))
                .execute();

        Trip outbound = createTripAt(nowVn().plusDays(2), new BigDecimal("200000"));
        Trip back = createReturnTripFor(outbound, nowVn().plusDays(4), new BigDecimal("300000"));

        Map<String, Object> rtInput = Map.of(
                "passengerName", "Khách Khứ Hồi",
                "passengerPhone", "0903333333",
                "passengerEmail", "rt@mail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", back.getId(),
                "returnSeats", List.of("B01"),
                "couponCode", code
        );

        String paymentRef = graphQl(customerToken).document(BOOK_ROUND_TRIP).variable("in", rtInput).execute()
                .path("bookRoundTripSeats.subtotalAmount").entity(Double.class).isEqualTo(500000.0)
                .path("bookRoundTripSeats.discountAmount").entity(Double.class).isEqualTo(100000.0)
                .path("bookRoundTripSeats.totalAmount").entity(Double.class).isEqualTo(400000.0)
                .path("bookRoundTripSeats.couponCode").entity(String.class).isEqualTo(code)
                .path("bookRoundTripSeats.paymentRef").entity(String.class).get();

        // Thanh toán 1 lần 400,000 VND trên VNPay
        graphQl(customerToken).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success ticketCodes } }")
                .variable("q", signedReturnQuery(paymentRef, 400000)).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true)
                .path("vnpayReturn.ticketCodes").entityList(String.class).hasSize(2);

        List<Ticket> savedTickets = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(paymentRef);
        Ticket outTicket = savedTickets.stream().filter(t -> t.getTrip().getId().equals(outbound.getId())).findFirst().orElseThrow();
        Ticket retTicket = savedTickets.stream().filter(t -> t.getTrip().getId().equals(back.getId())).findFirst().orElseThrow();

        assertThat(outTicket.getTotalPrice()).isEqualByComparingTo("160000.00");
        assertThat(outTicket.getDiscountAmount()).isEqualByComparingTo("40000.00");
        assertThat(retTicket.getTotalPrice()).isEqualByComparingTo("240000.00");
        assertThat(retTicket.getDiscountAmount()).isEqualByComparingTo("60000.00");

        // Khi hủy vé chiều đi trước >24h, số tiền hoàn 100% tính trên giá thực trả sau giảm (160,000đ, không phải 200,000đ)
        graphQl(customerToken).document("query($id: ID!) { previewCancelTicket(ticketId: $id) { refundAmount } }")
                .variable("id", outTicket.getId()).execute()
                .path("previewCancelTicket.refundAmount").entity(Double.class).isEqualTo(160000.0);
    }

    @Test
    void notifications_preventsIdor_supportsNoEmailUsers_andGenerates24hReminders() throws Exception {
        String userAToken = newCustomerToken("notiA");
        String userBToken = newCustomerToken("notiB");
        String staffToken = tokenFor("nhanvien");

        // Xóa email của User A để chứng minh khách không khai báo email vẫn nhận đủ thông báo in-app
        String userAUsername = graphQl(userAToken).document("query { me { username } }").execute()
                .path("me.username").entity(String.class).get();
        User userA = userRepository.findByUsername(userAUsername).orElseThrow();
        userA.setEmail(null);
        userRepository.saveAndFlush(userA);

        // Chuyến khởi hành sau 24 giờ (nằm trong cửa sổ quét 23h..25h của createTripReminders)
        Trip trip24h = createTripAt(nowVn().plusHours(24), new BigDecimal("250000"));
        String ref = graphQl(userAToken).document(BOOK).variable("tripId", trip24h.getId())
                .variable("in", Map.of("passengerName", "Khách Không Email", "passengerPhone", "0904444444",
                        "passengerEmail", "", "seats", List.of("A05")))
                .execute().path("bookSeats.paymentRef").entity(String.class).get();

        graphQl(userAToken).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success } }")
                .variable("q", signedReturnQuery(ref, 250000)).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true);

        // Chờ listener bất đồng bộ ghi nhận thông báo BOOKING (tối đa 2 giây)
        waitForNotificationType(userAToken, "BOOKING");

        // Quét nhắc lịch 24h (chạy 2 lần liên tiếp để kiểm tra chống trùng dedupKey)
        notificationService.createTripReminders();
        notificationService.createTripReminders();

        List<Map<String, Object>> items = fetchNotificationItems(userAToken);
        assertThat(items.stream().filter(i -> "TRIP_REMINDER".equals(i.get("type"))).count()).isEqualTo(1);
        String userANotificationId = String.valueOf(items.get(0).get("id"));

        // Chống IDOR: User B không được đánh dấu đã đọc thông báo của User A
        graphQl(userBToken).document("mutation($id: ID!) { markNotificationRead(id: $id) { id } }")
                .variable("id", userANotificationId).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST);

        // Hủy vé (>24h: dùng chuyến 30h) + duyệt hoàn tiền -> sinh thông báo CANCELLATION & REFUND
        Trip trip30h = createTripAt(nowVn().plusHours(30), new BigDecimal("200000"));
        String refCancel = graphQl(userAToken).document(BOOK).variable("tripId", trip30h.getId())
                .variable("in", Map.of("passengerName", "Khách Không Email", "passengerPhone", "0904444444",
                        "seats", List.of("A06")))
                .execute().path("bookSeats.paymentRef").entity(String.class).get();
        graphQl(userAToken).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success } }")
                .variable("q", signedReturnQuery(refCancel, 200000)).execute();
        Long cancelTicketId = ticketRepository.findByPaymentRefOrderBySeatNumberAsc(refCancel).get(0).getId();

        graphQl(userAToken).document("""
                        mutation($id: ID!) {
                          cancelMyTicket(ticketId: $id, input: {
                            reason: "Đổi lịch",
                            refundBankName: "VCB",
                            refundAccountNumber: "0123456789",
                            refundAccountHolder: "KHACH A"
                          }) { id }
                        }
                        """)
                .variable("id", cancelTicketId).execute();
        waitForNotificationType(userAToken, "CANCELLATION");

        graphQl(staffToken).document("mutation($id: ID!) { confirmRefund(ticketId: $id, refundNote: \"GD123\") { id } }")
                .variable("id", cancelTicketId).execute();
        waitForNotificationType(userAToken, "REFUND");

        // User A đánh dấu đọc 1 mục và đọc tất cả -> unreadCount = 0
        graphQl(userAToken).document("mutation($id: ID!) { markNotificationRead(id: $id) { read } }")
                .variable("id", userANotificationId).execute()
                .path("markNotificationRead.read").entity(Boolean.class).isEqualTo(true);

        graphQl(userAToken).document("mutation { markAllNotificationsRead }").execute()
                .path("markAllNotificationsRead").entity(Boolean.class).isEqualTo(true);

        graphQl(userAToken).document("query { notifications { unreadCount } }").execute()
                .path("notifications.unreadCount").entity(Integer.class).isEqualTo(0);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchNotificationItems(String token) {
        return graphQl(token).document(NOTIFICATIONS_QUERY).execute()
                .path("notifications.items").entityList(Map.class).get()
                .stream().map(m -> (Map<String, Object>) m).toList();
    }

    private void waitForNotificationType(String token, String expectedType) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (System.currentTimeMillis() < deadline) {
            List<Map<String, Object>> items = fetchNotificationItems(token);
            if (items.stream().anyMatch(i -> expectedType.equals(i.get("type")))) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(fetchNotificationItems(token))
                .extracting(i -> i.get("type"))
                .contains(expectedType);
    }
}
