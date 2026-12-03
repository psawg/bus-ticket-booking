package com.sgu.busticket.service;

import com.sgu.busticket.config.ImageHelper;
import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Trip;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TripSearchToolTest {

    private TripSearchService tripSearchService;
    private TicketService ticketService;
    private TripSearchTool tool;

    @BeforeEach
    void setUp() {
        tripSearchService = mock(TripSearchService.class);
        ticketService = mock(TicketService.class);
        tool = new TripSearchTool(tripSearchService, ticketService, new ImageHelper());
    }

    private Trip tripWith(long id, BigDecimal price, int seatCount) {
        Bus bus = new Bus();
        bus.setBusName("Xe Giường Nằm");
        bus.setSeatCount(seatCount);
        Route route = new Route();
        route.setDeparture("TP. Hồ Chí Minh");
        route.setDestination("Đà Lạt");
        Trip trip = new Trip();
        trip.setId(id);
        trip.setBus(bus);
        trip.setRoute(route);
        trip.setPrice(price);
        trip.setDepartureTime(LocalDateTime.now().plusDays(1));
        trip.setArrivalTime(LocalDateTime.now().plusDays(1).plusHours(6));
        return trip;
    }

    @Test
    void searchTrips_withAllBlankFilters_returnsMappedResultsWithoutThrowing() {
        when(tripSearchService.search(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(tripWith(1L, new BigDecimal("200000"), 40)));
        when(ticketService.countBookedSeats(1L)).thenReturn(5L);

        List<TripSearchTool.TripOption> result = tool.searchTrips(null, null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).departure()).isEqualTo("TP. Hồ Chí Minh");
        assertThat(result.get(0).destination()).isEqualTo("Đà Lạt");
        assertThat(result.get(0).availableSeats()).isEqualTo(35);
        org.mockito.Mockito.verify(tripSearchService).search(null, null, null, null, null, "time_asc");
    }

    @Test
    void searchTrips_capsResultsAtTenEvenWhenManyTripsMatch() {
        List<Trip> many = java.util.stream.IntStream.range(0, 25)
                .mapToObj(i -> tripWith(i, new BigDecimal("100000"), 40))
                .toList();
        when(tripSearchService.search(any(), any(), any(), any(), any(), any())).thenReturn(many);
        when(ticketService.countBookedSeats(any())).thenReturn(0L);

        List<TripSearchTool.TripOption> result = tool.searchTrips("TP. Hồ Chí Minh", "Đà Lạt", null);

        assertThat(result).hasSize(10);
    }

    @Test
    void tripOption_hasNoCustomerIdentifyingField() {
        List<String> fieldNames = java.util.Arrays.stream(TripSearchTool.TripOption.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();

        assertThat(fieldNames).containsExactly(
                "departure", "destination", "departureTime", "arrivalTime", "price", "busType", "availableSeats");
    }

    @Test
    void searchTrips_excludesTripsThatHaveAlreadyDeparted() {
        Trip pastTrip = tripWith(1L, new BigDecimal("100000"), 40);
        pastTrip.setDepartureTime(LocalDateTime.now().minusHours(2));
        Trip futureTrip = tripWith(2L, new BigDecimal("200000"), 40);

        when(tripSearchService.search(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(pastTrip, futureTrip));
        when(ticketService.countBookedSeats(any())).thenReturn(0L);

        List<TripSearchTool.TripOption> result = tool.searchTrips(null, null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).price()).isEqualTo(new BigDecimal("200000"));
    }

    @Test
    void onlyOneToolIsRegistered_namedSearchTrips() {
        org.springframework.ai.tool.ToolCallback[] callbacks = org.springframework.ai.tool.method.MethodToolCallbackProvider
                .builder().toolObjects(tool).build().getToolCallbacks();

        assertThat(callbacks).hasSize(1);
        assertThat(callbacks[0].getToolDefinition().name()).isEqualTo("searchTrips");
    }
}
