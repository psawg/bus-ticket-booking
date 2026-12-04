package com.sgu.busticket.graphql;

import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class StaffOperationsTest extends GraphQlTestSupport {

    private static final String SEARCH = """
            query($kw: String) { searchTickets(keyword: $kw, status: "ALL") { ticketCode } }
            """;
    private static final String CHECK_IN = """
            mutation($id: ID!) { checkInTicket(ticketId: $id) { status } }
            """;
    private static final String TRIP_TICKETS = """
            query($id: ID!) { tripById(id: $id) { tickets { passengerName } } }
            """;
    private static final String REFUND_TICKETS = """
            query($kw: String, $ps: String) {
              refundTickets(keyword: $kw, paymentStatus: $ps) {
                id ticketCode paymentStatus refundAmount refundedBy refundedAt refundNote
              }
            }
            """;
    private static final String CANCEL_STAFF = """
            mutation($id: ID!, $reason: String) {
              cancelTicket(ticketId: $id, reason: $reason) {
                status paymentStatus refundAmount cancelReason
              }
            }
            """;
    private static final String CONFIRM_REFUND = """
            mutation($id: ID!, $note: String) {
              confirmRefund(ticketId: $id, refundNote: $note) {
                paymentStatus refundedBy refundedAt refundNote
              }
            }
            """;

    private LocalDateTime nowVn() {
        return LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
    }

    @Test
    void searchTickets_asEmployee_ok() {
        Ticket ticket = createPaidTicket(createTrip(), "A01");
        graphQl(tokenFor("nhanvien")).document(SEARCH).variable("kw", ticket.getTicketCode()).execute()
                .path("searchTickets[*].ticketCode").entityList(String.class).containsExactly(ticket.getTicketCode());
    }

    @Test
    void searchTickets_anonymous_forbidden() {
        graphQlTester.document(SEARCH).variable("kw", "SGU").execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);
    }

    @Test
    void checkIn_asCustomer_forbidden() {
        Ticket ticket = createPaidTicket(createTrip(), "A02");
        graphQl(tokenFor("khachhang")).document(CHECK_IN).variable("id", ticket.getId()).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
    }

    @Test
    void tripTickets_hiddenFromAnonymous() {
        Trip trip = createTrip();
        createPaidTicket(trip, "A03");

        graphQlTester.document(TRIP_TICKETS).variable("id", trip.getId()).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);

        graphQl(tokenFor("nhanvien")).document(TRIP_TICKETS).variable("id", trip.getId()).execute()
                .path("tripById.tickets[*].passengerName").entityList(String.class).containsExactly("Hành Khách Test");
    }

    @Test
    void cancelTicket_byStaff_appliesTimeTiersAndBlocksCheckedIn() {
        String staffToken = tokenFor("nhanvien");

        // 1. >= 24h: hoàn 100% + REFUND_PENDING
        Trip trip48h = createTripAt(nowVn().plusHours(48), new BigDecimal("200000"));
        Ticket t100 = createPaidTicket(trip48h, "A01");
        graphQl(staffToken).document(CANCEL_STAFF)
                .variable("id", t100.getId())
                .variable("reason", "Khách báo hủy qua quầy")
                .execute()
                .path("cancelTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelTicket.paymentStatus").entity(String.class).isEqualTo("REFUND_PENDING")
                .path("cancelTicket.refundAmount").entity(Double.class).isEqualTo(200000.0);

        // 2. 4h - <24h: hoàn 70% + REFUND_PENDING
        Trip trip12h = createTripAt(nowVn().plusHours(12), new BigDecimal("200000"));
        Ticket t70 = createPaidTicket(trip12h, "A02");
        graphQl(staffToken).document(CANCEL_STAFF)
                .variable("id", t70.getId())
                .execute()
                .path("cancelTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelTicket.paymentStatus").entity(String.class).isEqualTo("REFUND_PENDING")
                .path("cancelTicket.refundAmount").entity(Double.class).isEqualTo(140000.0);

        // 3. < 4h: FR-017 cho phép hủy nhả ghế nhưng hoàn 0đ và không chuyển REFUND_PENDING
        Trip trip2h = createTripAt(nowVn().plusHours(2), new BigDecimal("200000"));
        Ticket t0 = createPaidTicket(trip2h, "A03");
        graphQl(staffToken).document(CANCEL_STAFF)
                .variable("id", t0.getId())
                .execute()
                .path("cancelTicket.status").entity(String.class).isEqualTo("CANCELLED")
                .path("cancelTicket.paymentStatus").entity(String.class).isEqualTo("PAID")
                .path("cancelTicket.refundAmount").entity(Double.class).isEqualTo(0.0);

        // Ghế A03 đã nhả -> bán lại được ngay
        assertThat(createPaidTicket(trip2h, "A03").getSeatNumber()).isEqualTo("A03");

        // 4. Đã CHECKED_IN -> chặn kể cả với nhân viên
        Ticket checkedIn = createPaidTicket(trip48h, "A04");
        ticketService.checkInTicket(checkedIn.getId(), "Trần Minh Điều Hành");
        graphQl(staffToken).document(CANCEL_STAFF)
                .variable("id", checkedIn.getId())
                .execute()
                .errors().expect(e -> e.getMessage().contains("đã check-in"));
    }

    @Test
    void checkIn_rejectsDuplicateCancelledUnpaidAndMissingTickets() {
        String staffToken = tokenFor("nhanvien");
        Trip trip = createTripAt(nowVn().plusHours(48), new BigDecimal("200000"));

        // Lần 1 thành công, lần 2 bị chặn bằng lỗi tiếng Việt rõ ràng (không thành công im lặng)
        Ticket ticket = createPaidTicket(trip, "A01");
        graphQl(staffToken).document(CHECK_IN).variable("id", ticket.getId()).execute()
                .path("checkInTicket.status").entity(String.class).isEqualTo("CHECKED_IN");
        graphQl(staffToken).document(CHECK_IN).variable("id", ticket.getId()).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().contains("đã check-in trước đó"));

        // Vé đã hủy
        Ticket cancelled = createPaidTicket(trip, "A02");
        ticketService.cancelTicket(cancelled.getId(), "Khách hủy");
        graphQl(staffToken).document(CHECK_IN).variable("id", cancelled.getId()).execute()
                .errors().expect(e -> e.getMessage().contains("đã bị hủy"));

        // Vé chưa thanh toán (đang giữ ghế)
        Ticket pending = ticketService.bookSeatsOnline(trip, null, "Khách Chưa Trả", "0909111222",
                "noreply@example.invalid", java.util.List.of("A03")).get(0);
        graphQl(staffToken).document(CHECK_IN).variable("id", pending.getId()).execute()
                .errors().expect(e -> e.getMessage().contains("chưa thanh toán"));

        // Vé không tồn tại
        graphQl(staffToken).document(CHECK_IN).variable("id", 999999999L).execute()
                .errors().expect(e -> e.getMessage().contains("Không tìm thấy vé"));
    }

    @Test
    void refundTicketsAndConfirmRefund_workflowAndRbac() {
        String staffToken = tokenFor("nhanvien");
        String adminToken = tokenFor("admin");
        String customerToken = tokenFor("khachhang");

        Trip trip = createTripAt(nowVn().plusHours(36), new BigDecimal("300000"));
        Ticket ticket = createPaidTicket(trip, "B01");
        ticketService.cancelTicket(ticket.getId(), "Khách hủy tại quầy");

        // CUSTOMER bị chặn truy cập màn hình và thao tác duyệt hoàn tiền
        graphQl(customerToken).document(REFUND_TICKETS)
                .variable("kw", ticket.getTicketCode())
                .variable("ps", "REFUND_PENDING")
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        graphQl(customerToken).document(CONFIRM_REFUND)
                .variable("id", ticket.getId())
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        // EMPLOYEE và ADMIN xem được danh sách REFUND_PENDING
        graphQl(staffToken).document(REFUND_TICKETS)
                .variable("kw", ticket.getTicketCode())
                .variable("ps", "REFUND_PENDING")
                .execute()
                .path("refundTickets[*].ticketCode").entityList(String.class).containsExactly(ticket.getTicketCode());

        // Xác nhận hoàn tiền kèm ghi chú/mã giao dịch tùy chọn
        graphQl(adminToken).document(CONFIRM_REFUND)
                .variable("id", ticket.getId())
                .variable("note", "FT261128000999 - VCB")
                .execute()
                .path("confirmRefund.paymentStatus").entity(String.class).isEqualTo("REFUNDED")
                .path("confirmRefund.refundNote").entity(String.class).isEqualTo("FT261128000999 - VCB")
                .path("confirmRefund.refundedBy").entity(String.class).satisfies(by -> assertThat(by).isNotBlank())
                .path("confirmRefund.refundedAt").entity(String.class).satisfies(at -> assertThat(at).isNotBlank());

        // Chống xác nhận trùng lặp khi vé đã REFUNDED
        graphQl(staffToken).document(CONFIRM_REFUND)
                .variable("id", ticket.getId())
                .execute()
                .errors().expect(e -> e.getMessage().contains("đã được hoàn tiền trước đó"));

        // Vé đã chuyển sang bộ lọc REFUNDED
        graphQl(staffToken).document(REFUND_TICKETS)
                .variable("kw", ticket.getTicketCode())
                .variable("ps", "REFUNDED")
                .execute()
                .path("refundTickets[*].ticketCode").entityList(String.class).containsExactly(ticket.getTicketCode());
    }
}
