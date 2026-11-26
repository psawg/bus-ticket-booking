package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.service.VnPayService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;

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
    private static final String MY_TICKETS = "query { myTickets { id status paymentStatus } }";
    private static final String CANCEL_MY = "mutation($id: ID!) { cancelMyTicket(ticketId: $id) { paymentStatus } }";

    @Autowired
    private VnPayService vnPayService;

    private Map<String, Object> bookingInput(String... seats) {
        return Map.of("passengerName", "Nguyễn Văn Khách", "passengerPhone", "0901000003",
                "passengerEmail", "customer@gmail.com", "seats", List.of(seats));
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
    void cancelMyTicket_paidTicket_setsRefundPending() {
        String token = tokenFor("khachhang");
        String ref = book(token, createTrip(), "A08");
        pay(token, ref, 250000);
        String ticketId = ticketIdOf(token, ref);
        graphQl(token).document(CANCEL_MY).variable("id", ticketId).execute()
                .path("cancelMyTicket.paymentStatus").entity(String.class).isEqualTo("REFUND_PENDING");
    }

    @Test
    void cancelMyTicket_otherUsersTicket_isRejected() {
        String token = tokenFor("khachhang");
        String ticketId = ticketIdOf(token, book(token, createTrip(), "A09"));
        graphQl(otherCustomerToken()).document(CANCEL_MY).variable("id", ticketId).execute()
                .errors().expect(e -> "Không thể hủy vé này (vé đã được check-in hoặc không hợp lệ).".equals(e.getMessage()));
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
        graphQl(token).document("mutation($r: String!) { createVnPayUrl(paymentRef: $r) }")
                .variable("r", ref).execute()
                .path("createVnPayUrl").entity(String.class)
                .satisfies(url -> assertThat(url).startsWith("http://localhost:8080/vnpay-sim/checkout?"));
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
