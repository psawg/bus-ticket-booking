package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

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
}
