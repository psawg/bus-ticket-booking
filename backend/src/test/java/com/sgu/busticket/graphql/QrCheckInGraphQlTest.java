package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

class QrCheckInGraphQlTest extends GraphQlTestSupport {

    @MockitoBean
    private JavaMailSender javaMailSender;

    private static final String BOOK_SEATS = """
            mutation($tripId: ID!, $in: BookingInput!) {
              bookSeats(tripId: $tripId, input: $in) {
                paymentRef
                tickets { id ticketCode status }
              }
            }
            """;

    private static final String MY_TICKETS_QR = """
            query {
              myTickets {
                id ticketCode status paymentStatus qrPayload qrCodeDataUrl
              }
            }
            """;

    private static final String SELL_OFFLINE_QR = """
            mutation($tripId: ID!, $in: OfflineBookingInput!) {
              sellTicketsOffline(tripId: $tripId, input: $in) {
                id ticketCode status paymentStatus qrPayload qrCodeDataUrl
              }
            }
            """;

    private static final String TICKET_BY_QR = """
            query($qr: String!, $tripId: ID) {
              ticketByQr(qrContent: $qr, expectedTripId: $tripId) {
                valid code message autoCheckedIn
                ticket { id ticketCode status paymentStatus checkedInBy }
              }
            }
            """;

    private static final String SCAN_AND_CHECKIN = """
            mutation($qr: String!, $tripId: ID, $auto: Boolean) {
              scanAndCheckInQr(qrContent: $qr, expectedTripId: $tripId, autoCheckIn: $auto) {
                valid code message autoCheckedIn
                ticket { id ticketCode status paymentStatus checkedInBy }
              }
            }
            """;

    private static final String RESEND_EMAIL = """
            mutation($id: ID!) {
              resendTicketEmail(ticketId: $id)
            }
            """;

    @Test
    void myTickets_returnsQrForPaidAndNullForPendingOrCancelled() {
        String username = "qruser_" + UUID.randomUUID().toString().substring(0, 6);
        String token = registerCustomer(username, "123456");
        Trip trip = createTripAt(LocalDateTime.now().plusDays(3));

        // 1. Đặt vé PENDING_PAYMENT (chưa thanh toán)
        String pendingRef = graphQl(token).document(BOOK_SEATS)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách QR",
                        "passengerPhone", "0909111222",
                        "passengerEmail", username + "@mail.com",
                        "seats", List.of("A01")))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();

        // 2. Đặt vé thứ 2 và thanh toán PAID
        String paidRef = graphQl(token).document(BOOK_SEATS)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách QR",
                        "passengerPhone", "0909111222",
                        "passengerEmail", username + "@mail.com",
                        "seats", List.of("A02")))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();
        ticketService.confirmOnlinePayment(paidRef, "QR_BANK");

        // 3. Đặt vé thứ 3, thanh toán rồi hủy (CANCELLED)
        String cancelRef = graphQl(token).document(BOOK_SEATS)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách QR",
                        "passengerPhone", "0909111222",
                        "passengerEmail", username + "@mail.com",
                        "seats", List.of("A03")))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();
        Long cancelledId = ticketService.confirmOnlinePayment(cancelRef, "QR_BANK").get(0).getId();

        graphQl(token).document("""
                        mutation($id: ID!, $in: CancelTicketInput) { cancelMyTicket(ticketId: $id, input: $in) { id } }
                        """)
                .variable("id", cancelledId)
                .variable("in", Map.of(
                        "reason", "Đổi lịch",
                        "refundBankName", "Vietcombank",
                        "refundAccountNumber", "0123456789",
                        "refundAccountHolder", "KHACH QR"))
                .execute()
                .errors().verify();

        assertThat(pendingRef).isNotBlank();

        List<Map<String, Object>> myTickets = graphQl(token).document(MY_TICKETS_QR).execute()
                .path("myTickets").entityList(new ParameterizedTypeReference<Map<String, Object>>() {})
                .get();

        Map<String, Object> paidRow = myTickets.stream()
                .filter(t -> "BOOKED".equals(t.get("status")))
                .findFirst().orElseThrow();
        Map<String, Object> pendingRow = myTickets.stream()
                .filter(t -> "PENDING_PAYMENT".equals(t.get("status")))
                .findFirst().orElseThrow();
        Map<String, Object> cancelledRow = myTickets.stream()
                .filter(t -> "CANCELLED".equals(t.get("status")))
                .findFirst().orElseThrow();

        assertThat((String) paidRow.get("qrPayload")).isEqualTo("SGU-TICKET|" + paidRow.get("ticketCode"));
        assertThat((String) paidRow.get("qrCodeDataUrl")).startsWith("data:image/png;base64,");
        assertThat(pendingRow.get("qrPayload")).isNull();
        assertThat(pendingRow.get("qrCodeDataUrl")).isNull();
        assertThat(cancelledRow.get("qrPayload")).isNull();
        assertThat(cancelledRow.get("qrCodeDataUrl")).isNull();

        verifyNoInteractions(javaMailSender);
    }

    @Test
    void sellTicketsOffline_returnsQrFieldsImmediatelyForPos() {
        Trip trip = createTrip();
        List<Map<String, Object>> sold = graphQl(tokenFor("nhanvien")).document(SELL_OFFLINE_QR)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách Quầy POS",
                        "passengerPhone", "0909888777",
                        "passengerEmail", "pos@example.com",
                        "paymentMethod", "CASH",
                        "seats", List.of("A01", "A02")))
                .execute()
                .path("sellTicketsOffline")
                .entityList(new ParameterizedTypeReference<Map<String, Object>>() {})
                .get();

        assertThat(sold).hasSize(2);
        for (Map<String, Object> tk : sold) {
            assertThat((String) tk.get("qrPayload")).isEqualTo("SGU-TICKET|" + tk.get("ticketCode"));
            assertThat((String) tk.get("qrCodeDataUrl")).startsWith("data:image/png;base64,");
        }
        verifyNoInteractions(javaMailSender);
    }

    @Test
    void qrScanAndAutoCheckIn_coversAllSevenStatusesAndRbac() {
        Trip trip1 = createTripAt(LocalDateTime.now().plusDays(2));
        Trip trip2 = createTripAt(LocalDateTime.now().plusDays(3));
        Ticket paidTicket = createPaidTicket(trip1, "A01");
        Ticket cancelledTicket = createPaidTicket(trip1, "A02");
        ticketService.cancelTicket(cancelledTicket.getId());

        // Tạo vé chưa thanh toán (PENDING_PAYMENT)
        String custUser = "unpaid_" + UUID.randomUUID().toString().substring(0, 6);
        String custToken = registerCustomer(custUser, "123456");
        String unpaidCode = graphQl(custToken).document(BOOK_SEATS)
                .variable("tripId", trip1.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách Chưa TT",
                        "passengerPhone", "0909333444",
                        "seats", List.of("A03")))
                .execute()
                .path("bookSeats.tickets[0].ticketCode").entity(String.class).get();

        // RBAC: CUSTOMER không được phép gọi ticketByQr hay scanAndCheckInQr
        graphQl(custToken).document(TICKET_BY_QR)
                .variable("qr", "SGU-TICKET|" + paidTicket.getTicketCode())
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        graphQl(custToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "SGU-TICKET|" + paidTicket.getTicketCode())
                .variable("auto", true)
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        String empToken = tokenFor("nhanvien");
        String adminToken = tokenFor("admin");

        // 1. VALID (hỗ trợ cả định dạng chuẩn lẫn mã vé thuần)
        graphQl(empToken).document(TICKET_BY_QR)
                .variable("qr", "sgu-ticket|" + paidTicket.getTicketCode().toLowerCase())
                .variable("tripId", trip1.getId())
                .execute()
                .path("ticketByQr.valid").entity(Boolean.class).isEqualTo(true)
                .path("ticketByQr.code").entity(String.class).isEqualTo("VALID")
                .path("ticketByQr.autoCheckedIn").entity(Boolean.class).isEqualTo(false);

        // 2. WRONG_TRIP khi lọc chuyến khác (kể cả bật Auto Check-in cũng phải chặn!)
        graphQl(empToken).document(SCAN_AND_CHECKIN)
                .variable("qr", paidTicket.getTicketCode())
                .variable("tripId", trip2.getId())
                .variable("auto", true)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(false)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("WRONG_TRIP")
                .path("scanAndCheckInQr.autoCheckedIn").entity(Boolean.class).isEqualTo(false);

        // 3. CHECKED_IN_OK với Auto Check-in (chạy bằng ADMIN và mã vé thuần)
        graphQl(adminToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "  " + paidTicket.getTicketCode() + "  ")
                .variable("tripId", trip1.getId())
                .variable("auto", true)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(true)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("CHECKED_IN_OK")
                .path("scanAndCheckInQr.autoCheckedIn").entity(Boolean.class).isEqualTo(true)
                .path("scanAndCheckInQr.ticket.status").entity(String.class).isEqualTo("CHECKED_IN");

        // 4. ALREADY_CHECKED_IN khi quét lại vé vừa lên xe
        graphQl(empToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "SGU-TICKET|" + paidTicket.getTicketCode())
                .variable("auto", true)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(false)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("ALREADY_CHECKED_IN");

        // 5. CANCELLED
        graphQl(empToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "SGU-TICKET|" + cancelledTicket.getTicketCode())
                .variable("auto", true)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(false)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("CANCELLED");

        // 6. UNPAID
        graphQl(empToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "SGU-TICKET|" + unpaidCode)
                .variable("auto", true)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(false)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("UNPAID");

        // 7. NOT_FOUND
        graphQl(empToken).document(SCAN_AND_CHECKIN)
                .variable("qr", "SGU-TICKET|SGU-KHONGTONTAI")
                .variable("auto", false)
                .execute()
                .path("scanAndCheckInQr.valid").entity(Boolean.class).isEqualTo(false)
                .path("scanAndCheckInQr.code").entity(String.class).isEqualTo("NOT_FOUND");
    }

    @Test
    void resendTicketEmail_enforcesOwnershipCooldownAndPaidState() {
        Trip trip = createTripAt(LocalDateTime.now().plusDays(3));
        String ownerUser = "owner_" + UUID.randomUUID().toString().substring(0, 6);
        String otherUser = "other_" + UUID.randomUUID().toString().substring(0, 6);
        String ownerToken = registerCustomer(ownerUser, "123456");
        String otherToken = registerCustomer(otherUser, "123456");

        String paidRef = graphQl(ownerToken).document(BOOK_SEATS)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Chủ Vé",
                        "passengerPhone", "0909555666",
                        "passengerEmail", ownerUser + "@mail.com",
                        "seats", List.of("B01")))
                .execute()
                .path("bookSeats.paymentRef").entity(String.class).get();
        Long paidTicketId = ticketService.confirmOnlinePayment(paidRef, "QR_BANK").get(0).getId();

        // Khách khác không được phép gửi lại email vé của người khác -> FORBIDDEN
        graphQl(otherToken).document(RESEND_EMAIL)
                .variable("id", paidTicketId).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        // Chủ vé gửi lại lần 1 -> thành công
        Boolean resentByOwner = graphQl(ownerToken).document(RESEND_EMAIL)
                .variable("id", paidTicketId).execute()
                .path("resendTicketEmail").entity(Boolean.class).get();
        assertThat(resentByOwner).isTrue();

        // Gửi lại lần 2 ngay trong vòng 60 giây -> bị chặn chống spam
        graphQl(ownerToken).document(RESEND_EMAIL)
                .variable("id", paidTicketId).execute()
                .errors().expect(e -> e.getMessage() != null && e.getMessage().contains("giây"));

        // Vé bán tại quầy có email -> EMPLOYEE được phép gửi lại email
        Long posTicketId = graphQl(tokenFor("nhanvien")).document(SELL_OFFLINE_QR)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Khách Quầy",
                        "passengerPhone", "0909777888",
                        "passengerEmail", "pos-resend@example.com",
                        "paymentMethod", "CASH",
                        "seats", List.of("B02")))
                .execute()
                .path("sellTicketsOffline[0].id").entity(Long.class).get();

        Boolean resentByEmp = graphQl(tokenFor("nhanvien")).document(RESEND_EMAIL)
                .variable("id", posTicketId).execute()
                .path("resendTicketEmail").entity(Boolean.class).get();
        assertThat(resentByEmp).isTrue();

        // Vé chưa thanh toán -> bị từ chối gửi lại email
        Long unpaidId = graphQl(ownerToken).document(BOOK_SEATS)
                .variable("tripId", trip.getId())
                .variable("in", Map.of(
                        "passengerName", "Chủ Vé",
                        "passengerPhone", "0909555666",
                        "passengerEmail", ownerUser + "@mail.com",
                        "seats", List.of("B03")))
                .execute()
                .path("bookSeats.tickets[0].id").entity(Long.class).get();

        graphQl(ownerToken).document(RESEND_EMAIL)
                .variable("id", unpaidId).execute()
                .errors().expect(e -> e.getMessage() != null && e.getMessage().contains("đã thanh toán"));

        verifyNoInteractions(javaMailSender);
    }
}
