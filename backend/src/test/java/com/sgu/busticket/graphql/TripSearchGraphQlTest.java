package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TripSearchGraphQlTest extends GraphQlTestSupport {

    private static final String SEARCH = """
            query($dep: String, $dest: String, $date: String, $sort: String) {
              searchTrips(departure: $dep, destination: $dest, departureDate: $date, sortBy: $sort) { id price departureTime route { departure destination } }
            }
            """;

    @Test
    void searchByDepartureAlias_matchesHoChiMinh() {
        createTripAt(LocalDate.now().plusDays(1).atTime(7, 0));

        List<Trip> trips = graphQl(null).document(SEARCH)
                .variable("dep", "hcm").variable("dest", null).variable("date", null).variable("sort", null)
                .execute().path("searchTrips").entityList(Trip.class).get();

        assertThat(trips).isNotEmpty();
    }

    @Test
    void searchSortedByPriceAscending() {
        createTripAt(LocalDate.now().plusDays(2).atTime(8, 0), new java.math.BigDecimal("500000"));
        createTripAt(LocalDate.now().plusDays(2).atTime(9, 0), new java.math.BigDecimal("100000"));

        List<Map<String, Object>> trips = graphQl(null).document(SEARCH)
                .variable("dep", null).variable("dest", null).variable("date", null).variable("sort", "price_asc")
                .execute().path("searchTrips").entityList(Map.class).get()
                .stream().map(m -> (Map<String, Object>) m).toList();

        List<Integer> prices = trips.stream().map(t -> ((Number) t.get("price")).intValue()).toList();
        assertThat(prices).isSorted();
    }

    @Test
    void searchTrips_excludesDepartedTripsEvenWhenSortedByPrice() {
        Trip pastCheap = createTripAt(java.time.LocalDateTime.now(com.sgu.busticket.config.TimeConfig.VIETNAM_ZONE).minusHours(2),
                new java.math.BigDecimal("50000"));
        Trip upcoming = createTripAt(java.time.LocalDateTime.now(com.sgu.busticket.config.TimeConfig.VIETNAM_ZONE).plusHours(5),
                new java.math.BigDecimal("300000"));

        List<Map<String, Object>> trips = graphQl(null).document(SEARCH)
                .variable("dep", null).variable("dest", null).variable("date", null).variable("sort", "price_asc")
                .execute().path("searchTrips").entityList(Map.class).get()
                .stream().map(m -> (Map<String, Object>) m).toList();

        List<String> ids = trips.stream().map(t -> String.valueOf(t.get("id"))).toList();
        assertThat(ids).contains(String.valueOf(upcoming.getId())).doesNotContain(String.valueOf(pastCheap.getId()));
    }
}
