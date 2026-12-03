package com.sgu.busticket.support;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.entity.Route;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.repository.BusRepository;
import com.sgu.busticket.repository.RouteRepository;
import com.sgu.busticket.repository.TripRepository;
import com.sgu.busticket.service.TicketService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.tester.AutoConfigureHttpGraphQlTester;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureHttpGraphQlTester
@ActiveProfiles("test")
public abstract class GraphQlTestSupport {

    protected static final String SEED_PASSWORD = "123456";

    @Autowired
    protected HttpGraphQlTester graphQlTester;

    protected HttpGraphQlTester graphQl(String token) {
        if (token == null) {
            return graphQlTester;
        }
        return graphQlTester.mutate().header("Authorization", "Bearer " + token).build();
    }

    @Autowired
    protected BusRepository busRepository;

    @Autowired
    protected RouteRepository routeRepository;

    @Autowired
    protected TripRepository tripRepository;

    @Autowired
    protected TicketService ticketService;

    // Chuyến mới: xe 40 ghế (biển số ngẫu nhiên), tuyến riêng, giá 250000, khởi hành 08:00 ngày mai
    protected Trip createTrip() {
        return createTripAt(LocalDate.now().plusDays(1).atTime(8, 0), new BigDecimal("250000"));
    }

    // Chuyến mới với mốc giờ khởi hành xác định (phục vụ kiểm thử chính sách hủy 24h / 4h không phụ thuộc giờ chạy test)
    protected Trip createTripAt(LocalDateTime departureTime) {
        return createTripAt(departureTime, new BigDecimal("250000"));
    }

    protected Trip createTripAt(LocalDateTime departureTime, BigDecimal price) {
        Bus bus = new Bus();
        bus.setLicensePlate("TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        bus.setBusName("Xe Test - Giường nằm");
        bus.setSeatCount(40);
        busRepository.save(bus);

        Route route = new Route();
        route.setDeparture("TP. Hồ Chí Minh");
        route.setDestination("Đà Lạt " + UUID.randomUUID().toString().substring(0, 4));
        route.setDistanceKm(300.0);
        routeRepository.save(route);

        Trip trip = new Trip();
        trip.setBus(bus);
        trip.setRoute(route);
        trip.setDepartureTime(departureTime);
        trip.setArrivalTime(departureTime.plusHours(6));
        trip.setPrice(price);
        return tripRepository.save(trip);
    }

    // Chuyến về đối xứng đúng chiều ngược lại của chuyến đi (phục vụ kiểm thử vé khứ hồi)
    protected Trip createReturnTripFor(Trip outbound, LocalDateTime departureTime, BigDecimal price) {
        Bus bus = new Bus();
        bus.setLicensePlate("TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        bus.setBusName("Xe Test - Giường nằm");
        bus.setSeatCount(40);
        busRepository.save(bus);

        Route route = new Route();
        route.setDeparture(outbound.getRoute().getDestination());
        route.setDestination(outbound.getRoute().getDeparture());
        route.setDistanceKm(outbound.getRoute().getDistanceKm());
        routeRepository.save(route);

        Trip trip = new Trip();
        trip.setBus(bus);
        trip.setRoute(route);
        trip.setDepartureTime(departureTime);
        trip.setArrivalTime(departureTime.plusHours(6));
        trip.setPrice(price);
        return tripRepository.save(trip);
    }

    // Vé bán tại quầy: trạng thái BOOKED + PAID
    protected Ticket createPaidTicket(Trip trip, String seat) {
        return ticketService.bookSeatsOffline(trip, "Hành Khách Test", "0909123456",
                null, List.of(seat), "CASH").get(0);
    }

    protected String tokenFor(String username) {
        return tokenFor(username, SEED_PASSWORD);
    }

    // Đăng ký khách hàng mới (không đụng tới tài khoản seed), trả về JWT
    protected String registerCustomer(String username, String password) {
        return graphQlTester.document("""
                        mutation($in: RegisterInput!) { register(input: $in) { token } }
                        """)
                .variable("in", java.util.Map.of("username", username, "password", password,
                        "fullName", "Khách " + username, "phone", "0909000000", "email", username + "@mail.com"))
                .execute()
                .path("register.token").entity(String.class).get();
    }

    protected String tokenFor(String username, String password) {
        return graphQlTester.document("""
                        mutation($u: String!, $p: String!) { login(username: $u, password: $p) { token } }
                        """)
                .variable("u", username)
                .variable("p", password)
                .execute()
                .path("login.token").entity(String.class).get();
    }
}
