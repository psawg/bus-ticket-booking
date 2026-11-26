package com.sgu.busticket.graphql;

import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import java.util.List;
import java.util.Map;

class StaffGraphQlTest extends GraphQlTestSupport {

    private static final String SELL = """
            mutation($tripId: ID!, $in: OfflineBookingInput!) {
              sellTicketsOffline(tripId: $tripId, input: $in) { status paymentStatus paymentRef }
            }
            """;

    private Map<String, Object> input(String... seats) {
        return Map.of("passengerName", "Khách Tại Quầy", "passengerPhone", "0909888777",
                "paymentMethod", "CASH", "seats", List.of(seats));
    }

    @Test
    void sellTicketsOffline_asEmployee_createsPaidTickets() {
        graphQl(tokenFor("nhanvien")).document(SELL).variable("tripId", createTrip().getId())
                .variable("in", input("A01", "A02")).execute()
                .path("sellTicketsOffline[*].status").entityList(String.class).containsExactly("BOOKED", "BOOKED")
                .path("sellTicketsOffline[*].paymentStatus").entityList(String.class).containsExactly("PAID", "PAID");
    }

    @Test
    void sellTicketsOffline_asCustomer_forbidden() {
        graphQl(tokenFor("khachhang")).document(SELL).variable("tripId", createTrip().getId())
                .variable("in", input("A03")).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
    }
}
