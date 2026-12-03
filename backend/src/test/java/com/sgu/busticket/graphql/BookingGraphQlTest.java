package com.sgu.busticket.graphql;

import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.VnPayService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BookingGraphQlTest extends GraphQlTestSupport {

    private static final String BOOK = """
            mutation($tripId: ID!, $in: BookingInput!) {
              bookSeats(tripId: $tripId, input: $in) { paymentRef status totalAmount tickets { id status } }
            }
            """;
    private static final String BOOK_ROUND_TRIP = """
            mutation($in: RoundTripBookingInput!) {
              bookRoundTripSeats(input: $in) { paymentRef status totalAmount tickets { id status } }
            }
            """;
    private static final String MY_TICKETS = "query { myTickets { id status paymentStatus refundAmount } }";
    private static final String PREVIEW_CANCEL = """
            query($id: ID!) {
              previewCancelTicket(ticketId: $id) {
                canCancel blockReason paymentStatus originalPrice refundPercentage feePercentage
                refundAmount feeAmount requiresRefundAccount
              }
            }
            """;
    private static final String CANCEL_MY = """
            mutation($id: ID!, $in: CancelTicketInput) {
              cancelMyTicket(ticketId: $id, input: $in) {
                status paymentStatus refundAmount cancelReason
                refundBankName refundAccountNumber refundAccountHolder
              }
            }
            """;

    @Autowired
    private VnPayService vnPayService;

    private LocalDateTime nowVn() {
        return LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
    }

    private Map<String, Object> bookingInput(String... seats) {
        return Map.of("passengerName", "Nguyễn Văn Khách", "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com", "seats", List.of(seats));
    }

    private Map<String, Object> validBankCancelInput(String reason, Integer expectedPct) {
        if (expectedPct == null) {
            return Map.of(
                    "reason", reason,
                    "refundBankName", "Vietcombank",
                    "refundAccountNumber", "0123456789",
                    "refundAccountHolder", "NGUYEN VAN KHACH"
            );
        }
        return Map.of(
                "reason", reason,
                "refundBankName", "Vietcombank",
                "refundAccountNumber", "0123456789",
                "refundAccountHolder", "NGUYEN VAN KHACH",
                "expectedRefundPercentage", expectedPct
        );
    }

    private String book(String token, Trip trip, String... seats) {
        return graphQl(token).document(BOOK).variable("tripId", trip.getId()).variable("in", bookingInput(seats))
                .execute().path("bookSeats.paymentRef").entity(String.class).get();
    }

    private String otherCustomerToken() {
        return registerCustomer("other_" + UUID.randomUUID().toString().substring(0, 8), "matkhau1");
    }

    // Giả lập cổng VNPay trả về: query string đã ký đúng chuẩn HMAC-SHA512
    private String signedReturnQuery(String paymentRef, long amountVnd) {
        String url = vnPayService.buildSignedReturnUrl(paymentRef, String.valueOf(amountVnd * 100),
                "Thanh toan ve xe", "00", "NCB");
        return url.substring(url.indexOf('?') + 1);
    }

    private void pay(String token, String paymentRef, long amountVnd) {
        graphQl(token).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success } }")
                .variable("q", signedReturnQuery(paymentRef, amountVnd)).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void bookSeats_createsPendingOrder() {
        graphQl(tokenFor("khachhang")).document(BOOK).variable("tripId", createTrip().getId())
                .variable("in", bookingInput("A01", "A02")).execute()
                .path("bookSeats.tickets").entityList(Object.class).hasSize(2)
                .path("bookSeats.status").entity(String.class).isEqualTo("PENDING_PAYMENT")
                .path("bookSeats.totalAmount").entity(Double.class).isEqualTo(500000.0);
    }

    @Test
    void bookSeats_takenSeat_rejected() {
        Trip trip = createTrip();
        String token = tokenFor("khachhang");
        book(token, trip, "A01");
        graphQl(token).document(BOOK).variable("tripId", trip.getId()).variable("in", bookingInput("A01")).execute()
                .errors().expect(e -> e.getMessage().contains("Ghế A01"));
    }

    @Test
    void bookSeats_anonymous_unauthorized() {
        graphQlTester.document(BOOK).variable("tripId", createTrip().getId()).variable("in", bookingInput("A01"))
                .execute().errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);
    }

    @Test
    void bookRoundTripSeats_combinesBothLegsIntoOnePaymentRefAndTotal() {
        String token = tokenFor("khachhang");
        Trip outbound = createTripAt(nowVn().plusDays(1), new BigDecimal("200000"));
        Trip back = createReturnTripFor(outbound, nowVn().plusDays(3), new BigDecimal("250000"));

        Map<String, Object> input = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", back.getId(),
                "returnSeats", List.of("B01", "B02")
        );

        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", input).execute()
                .path("bookRoundTripSeats.tickets").entityList(Object.class).hasSize(3)
                .path("bookRoundTripSeats.status").entity(String.class).isEqualTo("PENDING_PAYMENT")
                // 1 vé chiều đi (200,000) + 2 vé chiều về (250,000 x 2) = 700,000, cùng 1 paymentRef duy nhất
                .path("bookRoundTripSeats.totalAmount").entity(Double.class).isEqualTo(700000.0);
    }

    @Test
    void bookRoundTripSeats_rollsBackOutboundWhenReturnSeatUnavailable() {
        // Tài khoản mới, tách biệt khỏi dữ liệu mẫu dùng chung — để đếm myTickets chính xác tuyệt đối
        String token = otherCustomerToken();
        Trip outbound = createTripAt(nowVn().plusDays(1), new BigDecimal("200000"));
        Trip back = createReturnTripFor(outbound, nowVn().plusDays(3), new BigDecimal("250000"));
        createPaidTicket(back, "B01"); // ghế B01 chiều về đã có khách khác đặt trước

        Map<String, Object> input = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", back.getId(),
                "returnSeats", List.of("B01")
        );

        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", input).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST);

        // Chiều đi không được giữ chỗ dở dang khi chiều về thất bại (rollback toàn bộ giao dịch)
        graphQl(token).document(MY_TICKETS).execute().path("myTickets").entityList(Object.class).hasSize(0);
    }

    @Test
    void bookRoundTripSeats_rejectsReturnBeforeOutboundOrSameTrip() {
        String token = tokenFor("khachhang");
        Trip outbound = createTripAt(nowVn().plusDays(3), new BigDecimal("200000"));
        Trip earlierBack = createReturnTripFor(outbound, nowVn().plusDays(1), new BigDecimal("250000"));

        Map<String, Object> beforeInput = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", earlierBack.getId(),
                "returnSeats", List.of("B01")
        );
        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", beforeInput).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().contains("Ngày về phải lớn hơn hoặc bằng ngày đi"));

        // Cùng ngày nhưng giờ khởi hành chuyến về chưa qua giờ đến dự kiến của chuyến đi (+6h) -> từ chối
        Trip beforeArrivalBack = createReturnTripFor(outbound, outbound.getDepartureTime().plusHours(2), new BigDecimal("250000"));
        Map<String, Object> beforeArrivalInput = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", beforeArrivalBack.getId(),
                "returnSeats", List.of("B01")
        );
        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", beforeArrivalInput).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().contains("giờ đến dự kiến"));

        // Tuyến về không phải chiều đảo ngược của tuyến đi -> từ chối
        Trip unrelatedRouteTrip = createTripAt(nowVn().plusDays(5), new BigDecimal("250000"));
        Map<String, Object> wrongRouteInput = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", unrelatedRouteTrip.getId(),
                "returnSeats", List.of("B01")
        );
        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", wrongRouteInput).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().contains("chiều ngược lại"));

        Map<String, Object> sameTripInput = Map.of(
                "passengerName", "Nguyễn Văn Khách",
                "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com",
                "outboundTripId", outbound.getId(),
                "outboundSeats", List.of("A01"),
                "returnTripId", outbound.getId(),
                "returnSeats", List.of("B01")
        );
        graphQl(token).document(BOOK_ROUND_TRIP).variable("in", sameTripInput).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST);
    }

    @Test
    void paymentOrder_otherUsersRef_isRejected() {
        String ref = book(tokenFor("khachhang"), createTrip(), "A05");
        graphQl(otherCustomerToken()).document("query($r: String!) { paymentOrder(paymentRef: $r) { status } }")
                .variable("r", ref).execute()
                .errors().expect(e -> "Không tìm thấy đơn thanh toán!".equals(e.getMessage()));
    }

    @Test
    void vnpayReturn_validSignature_confirmsPayment() {
        String token = tokenFor("khachhang");
        String ref = book(token, createTrip(), "A06");
        pay(token, ref, 250000);
        graphQl(token).document("query($r: String!) { paymentOrder(paymentRef: $r) { status } }")
                .variable("r", ref).execute()
                .path("paymentOrder.status").entity(String.class).isEqualTo("BOOKED");

        String ref2 = book(token, createTrip(), "A07");
        String tampered = signedReturnQuery(ref2, 250000).replace("vnp_Amount=25000000", "vnp_Amount=100");
        graphQl(token).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success message } }")
                .variable("q", tampered).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(false)
                .path("vnpayReturn.message").entity(String.class).satisfies(m -> assertThat(m).contains("vnp_SecureHash"));
    }

    @Test
    void cancelMyTicket_paidTicketOver24Hours_refunds100PercentAndReleasesSeat() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(30), new BigDecimal("250000"));
        String ref = book(token, trip, "A08");
        pay(token, ref, 250000);
        String ticketId = ticketIdOf(token, ref);

        graphQl(token).document(PREVIEW_CANCEL).variable("id", ticketId).execute()
                .path("previewCancelTicket.canCancel").entity(Boolean.class).isEqualTo(true)
                .path("previewCancelTicket.refundPercentage").entity(Integer.class).isEqualTo(100)
                .path("previewCancelTicket.feePercentage").entity(Integer.class).isEqualTo(0)
                .path("previewCancelTicket.refundAmount").entity(Double.class).isEqualTo(250000.0)
                .path("previewCancelTicket.requiresRefundAccount").entity(Boolean.class).isEqualTo(true);

        graphQl(token).document(CANCEL_MY)
                .variable("id", ticketId)
                .variable("in", validBankCancelInput("Đổi lịch công tác", 100))
                .execute()
                .path("cancelMyTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelMyTicket.paymentStatus").entity(String.class).isEqualTo("REFUND_PENDING")
                .path("cancelMyTicket.refundAmount").entity(Double.class).isEqualTo(250000.0)
                .path("cancelMyTicket.cancelReason").entity(String.class).isEqualTo("Đổi lịch công tác")
                .path("cancelMyTicket.refundBankName").entity(String.class).isEqualTo("Vietcombank")
                .path("cancelMyTicket.refundAccountNumber").entity(String.class).isEqualTo("0123456789")
                .path("cancelMyTicket.refundAccountHolder").entity(String.class).isEqualTo("NGUYEN VAN KHACH");

        // Ghế A08 phải được nhả trống ngay để khách khác đặt lại được
        String rebookRef = book(otherCustomerToken(), trip, "A08");
        assertThat(rebookRef).startsWith("PAY-");
    }

    @Test
    void cancelMyTicket_paidTicketBetween4And24Hours_refunds70PercentAndDetectsTierDrift() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(12), new BigDecimal("200000"));
        String ref = book(token, trip, "A12");
        pay(token, ref, 200000);
        String ticketId = ticketIdOf(token, ref);

        graphQl(token).document(PREVIEW_CANCEL).variable("id", ticketId).execute()
                .path("previewCancelTicket.canCancel").entity(Boolean.class).isEqualTo(true)
                .path("previewCancelTicket.refundPercentage").entity(Integer.class).isEqualTo(70)
                .path("previewCancelTicket.feePercentage").entity(Integer.class).isEqualTo(30)
                .path("previewCancelTicket.refundAmount").entity(Double.class).isEqualTo(140000.0)
                .path("previewCancelTicket.feeAmount").entity(Double.class).isEqualTo(60000.0);

        // Nếu client gửi expectedRefundPercentage = 100 (lệch mốc), backend phải từ chối để khách xác nhận lại (FR-008)
        graphQl(token).document(CANCEL_MY)
                .variable("id", ticketId)
                .variable("in", validBankCancelInput("Bận việc", 100))
                .execute()
                .errors().expect(e -> e.getMessage().contains("Mức hoàn tiền đã thay đổi"));

        // Xác nhận lại với đúng mức 70%
        graphQl(token).document(CANCEL_MY)
                .variable("id", ticketId)
                .variable("in", validBankCancelInput("Bận việc", 70))
                .execute()
                .path("cancelMyTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelMyTicket.paymentStatus").entity(String.class).isEqualTo("REFUND_PENDING")
                .path("cancelMyTicket.refundAmount").entity(Double.class).isEqualTo(140000.0);
    }

    @Test
    void cancelMyTicket_paidTicketMissingOrInvalidBankInfo_rejected() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(36), new BigDecimal("250000"));
        String ref = book(token, trip, "A13");
        pay(token, ref, 250000);
        String ticketId = ticketIdOf(token, ref);

        graphQl(token).document(CANCEL_MY).variable("id", ticketId).execute()
                .errors().expect(e -> e.getMessage().contains("Tên ngân hàng"));

        graphQl(token).document(CANCEL_MY)
                .variable("id", ticketId)
                .variable("in", Map.of(
                        "refundBankName", "VCB",
                        "refundAccountNumber", "123",
                        "refundAccountHolder", "NGUYEN VAN A"
                ))
                .execute()
                .errors().expect(e -> e.getMessage().contains("Số tài khoản"));
    }

    @Test
    void cancelMyTicket_under4HoursOrDepartedOrCheckedIn_blocked() {
        String token = tokenFor("khachhang");

        // 1. Dưới 4 giờ
        Trip soonTrip = createTripAt(nowVn().plusHours(2), new BigDecimal("250000"));
        String refSoon = book(token, soonTrip, "B02");
        pay(token, refSoon, 250000);
        String soonId = ticketIdOf(token, refSoon);

        graphQl(token).document(PREVIEW_CANCEL).variable("id", soonId).execute()
                .path("previewCancelTicket.canCancel").entity(Boolean.class).isEqualTo(false)
                .path("previewCancelTicket.blockReason").entity(String.class).satisfies(m -> assertThat(m).contains("dưới 4 giờ"));

        graphQl(token).document(CANCEL_MY)
                .variable("id", soonId)
                .variable("in", validBankCancelInput("Hủy gấp", null))
                .execute()
                .errors().expect(e -> e.getMessage().contains("dưới 4 giờ"));

        // 2. Chuyến đã khởi hành: chặn đặt mới trực tiếp, và nếu đã đặt trước khi xe chạy thì chặn tự hủy sau khi xuất bến
        Trip pastTrip = createTripAt(nowVn().minusHours(1), new BigDecimal("250000"));
        graphQl(token).document(BOOK).variable("tripId", pastTrip.getId()).variable("in", bookingInput("B03")).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().contains("đã khởi hành"));

        Trip departedTrip = createTripAt(nowVn().plusHours(2), new BigDecimal("250000"));
        String refDep = book(token, departedTrip, "B03");
        pay(token, refDep, 250000);
        String depId = ticketIdOf(token, refDep);
        departedTrip.setDepartureTime(nowVn().minusHours(1));
        departedTrip.setArrivalTime(nowVn().plusHours(5));
        tripRepository.saveAndFlush(departedTrip);

        graphQl(token).document(CANCEL_MY)
                .variable("id", depId)
                .variable("in", validBankCancelInput("Hủy muộn", null))
                .execute()
                .errors().expect(e -> e.getMessage().contains("đã khởi hành"));

        // 3. Vé đã CHECKED_IN
        Trip futureTrip = createTripAt(nowVn().plusHours(40), new BigDecimal("250000"));
        String refCi = book(token, futureTrip, "B04");
        pay(token, refCi, 250000);
        String ciId = ticketIdOf(token, refCi);
        ticketService.checkInTicket(Long.valueOf(ciId), "Nhân viên Test");

        graphQl(token).document(PREVIEW_CANCEL).variable("id", ciId).execute()
                .path("previewCancelTicket.canCancel").entity(Boolean.class).isEqualTo(false)
                .path("previewCancelTicket.blockReason").entity(String.class).satisfies(m -> assertThat(m).contains("CHECKED_IN"));

        graphQl(token).document(CANCEL_MY)
                .variable("id", ciId)
                .variable("in", validBankCancelInput("Hủy sau check-in", null))
                .execute()
                .errors().expect(e -> e.getMessage().contains("CHECKED_IN"));
    }

    @Test
    void cancelMyTicket_pendingUnpaidTicket_releasesSeatWithZeroRefund() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(30), new BigDecimal("250000"));
        String ref = book(token, trip, "B05");
        String ticketId = ticketIdOf(token, ref);

        graphQl(token).document(PREVIEW_CANCEL).variable("id", ticketId).execute()
                .path("previewCancelTicket.canCancel").entity(Boolean.class).isEqualTo(true)
                .path("previewCancelTicket.refundAmount").entity(Double.class).isEqualTo(0.0)
                .path("previewCancelTicket.requiresRefundAccount").entity(Boolean.class).isEqualTo(false);

        graphQl(token).document(CANCEL_MY)
                .variable("id", ticketId)
                .variable("in", Map.of("reason", "Chưa muốn thanh toán"))
                .execute()
                .path("cancelMyTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelMyTicket.paymentStatus").entity(String.class).isEqualTo("PENDING")
                .path("cancelMyTicket.refundAmount").entity(Double.class).isEqualTo(0.0);

        // Ghế B05 phải được mở lại ngay
        assertThat(book(otherCustomerToken(), trip, "B05")).startsWith("PAY-");
    }

    @Test
    void cancelMyTicket_otherUsersTicket_isRejected() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(30), new BigDecimal("250000"));
        String ticketId = ticketIdOf(token, book(token, trip, "A09"));
        graphQl(otherCustomerToken()).document(CANCEL_MY).variable("id", ticketId).execute()
                .errors().expect(e -> "Không tìm thấy vé hợp lệ thuộc tài khoản của bạn!".equals(e.getMessage()));
    }

    @Test
    void submitReview_requiresCheckedIn() {
        String token = tokenFor("khachhang");
        String ref = book(token, createTrip(), "A10");
        pay(token, ref, 250000);
        graphQl(token).document("mutation($id: ID!) { submitReview(ticketId: $id, rating: 5, comment: \"Tốt\") { id } }")
                .variable("id", ticketIdOf(token, ref)).execute()
                .errors().expect(e -> "Chỉ có thể đánh giá sau khi đã hoàn thành chuyến đi (đã lên xe)!".equals(e.getMessage()));
    }

    @Test
    void createVnPayUrl_simulatorMode_isAbsoluteBackendUrl() {
        String token = tokenFor("khachhang");
        String ref = book(token, createTrip(), "A11");
        graphQl(token).document("mutation($r: String!, $b: String) { createVnPayUrl(paymentRef: $r, bankCode: $b) }")
                .variable("r", ref).variable("b", "VNPAYQR").execute()
                .path("createVnPayUrl").entity(String.class)
                .satisfies(url -> {
                    assertThat(url).startsWith("http://localhost:8080/vnpay-sim/checkout?");
                    assertThat(url).contains("vnp_BankCode=VNPAYQR");
                });
    }

    @Test
    void vnpayReturn_partialCancelledOrderAndIdempotentRetry_succeeds() {
        String token = tokenFor("khachhang");
        Trip trip = createTripAt(nowVn().plusHours(30), new BigDecimal("250000"));
        String ref = book(token, trip, "B08", "B09");

        // Hủy lẻ 1 vé (B08) trong đơn 2 vé chưa thanh toán
        String firstTicketId = ticketIdOf(token, ref);
        graphQl(token).document(CANCEL_MY)
                .variable("id", firstTicketId)
                .variable("in", Map.of("reason", "Đổi sang đi 1 người"))
                .execute()
                .path("cancelMyTicket.status").entity(String.class).isEqualTo("CANCELLED");

        // Đơn thanh toán giờ chỉ còn 1 vé (250.000đ) và vẫn tạo URL + thanh toán thành công
        graphQl(token).document("query($r: String!) { paymentOrder(paymentRef: $r) { status totalAmount seatList } }")
                .variable("r", ref).execute()
                .path("paymentOrder.status").entity(String.class).isEqualTo("PENDING_PAYMENT")
                .path("paymentOrder.totalAmount").entity(Double.class).isEqualTo(250000.0)
                .path("paymentOrder.seatList").entity(String.class).isEqualTo("B09");

        graphQl(token).document("mutation($r: String!) { createVnPayUrl(paymentRef: $r) }")
                .variable("r", ref).execute()
                .path("createVnPayUrl").entity(String.class)
                .satisfies(url -> assertThat(url).contains("vnp_Amount=25000000"));

        String returnQuery = signedReturnQuery(ref, 250000);
        graphQl(token).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success ticketCodes } }")
                .variable("q", returnQuery).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true)
                .path("vnpayReturn.ticketCodes").entityList(String.class).hasSize(1);

        // Gọi lại vnpayReturn lần 2 (giả lập F5 trang kết quả hoặc IPN đã xử lý trước) -> idempotent vẫn thành công
        graphQl(token).document("mutation($q: String!) { vnpayReturn(queryString: $q) { success } }")
                .variable("q", returnQuery).execute()
                .path("vnpayReturn.success").entity(Boolean.class).isEqualTo(true);

        // Kiểm tra đã lưu mã giao dịch cổng thanh toán
        assertThat(ticketService.getTicketsByPaymentRef(ref).stream()
                .filter(t -> "B09".equals(t.getSeatNumber()))
                .findFirst().orElseThrow().getGatewayTransactionNo()).isNotBlank();
    }

    @Test
    void myTickets_returnsOnlyOwnTickets() {
        String token = otherCustomerToken();
        book(token, createTrip(), "B01");
        graphQl(token).document(MY_TICKETS).execute()
                .path("myTickets").entityList(Object.class).hasSize(1);
    }

    private String ticketIdOf(String token, String paymentRef) {
        return graphQl(token).document("query($r: String!) { paymentOrder(paymentRef: $r) { tickets { id } } }")
                .variable("r", paymentRef).execute()
                .path("paymentOrder.tickets[0].id").entity(String.class).get();
    }
}
