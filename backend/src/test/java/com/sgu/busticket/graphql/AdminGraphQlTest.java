package com.sgu.busticket.graphql;

import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AdminGraphQlTest extends GraphQlTestSupport {

    private static final String SAVE_BUS = "mutation($in: BusInput!) { saveBus(input: $in) { id licensePlate } }";
    private static final String SAVE_TRIP = "mutation($in: TripInput!) { saveTrip(input: $in) { id } }";
    private static final String DASHBOARD = """
            query {
              dashboard {
                totalRevenue grossPaidRevenue totalRefundAmount
                pendingRefundAmount completedRefundAmount pendingRefundCount
                routeStats { routeName revenue }
                tripStats { revenue trip { id } }
                dailyRevenue { label value }
                monthlyRevenue { label value }
              }
            }
            """;

    @Autowired
    private UserRepository userRepository;

    private String admin() {
        return tokenFor("admin");
    }

    private LocalDateTime nowVn() {
        return LocalDateTime.now(TimeConfig.VIETNAM_ZONE);
    }

    @Test
    void saveBus_duplicatePlate_rejected() {
        String plate = "51B-" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        Map<String, Object> bus = Map.of("licensePlate", plate.toLowerCase(), "busName", "Phương Trang - Giường nằm", "seatCount", 40);
        graphQl(admin()).document(SAVE_BUS).variable("in", bus).execute()
                .path("saveBus.licensePlate").entity(String.class).isEqualTo(plate);

        graphQl(admin()).document(SAVE_BUS).variable("in", bus).execute()
                .errors().expect(e -> ("Biển số xe '" + plate + "' đã tồn tại trong hệ thống!").equals(e.getMessage()));

        graphQl(admin()).document(SAVE_BUS)
                .variable("in", Map.of("licensePlate", "51B-NEW-01", "busName", "Xe nhỏ", "seatCount", 3)).execute()
                .errors().expect(e -> "Số lượng ghế phải nằm trong khoảng từ 4 đến 100 ghế!".equals(e.getMessage()));
    }

    @Test
    void saveRoute_sameEndpoints_rejected() {
        graphQl(admin()).document("mutation($in: RouteInput!) { saveRoute(input: $in) { id } }")
                .variable("in", Map.of("departure", "Đà Lạt", "destination", "đà lạt", "distanceKm", 10.0)).execute()
                .errors().expect(e -> "Điểm khởi hành và điểm đến không được trùng nhau!".equals(e.getMessage()));
    }

    @Test
    void saveTrip_arrivalBeforeDeparture_rejected() {
        Trip existing = createTrip();
        Map<String, Object> input = new HashMap<>(Map.of(
                "routeId", existing.getRoute().getId(), "busId", existing.getBus().getId(),
                "departureTime", existing.getDepartureTime().plusHours(3).toString(),
                "arrivalTime", existing.getDepartureTime().plusHours(1).toString(), "price", 200000.0));
        graphQl(admin()).document(SAVE_TRIP).variable("in", input).execute()
                .errors().expect(e -> "Thời gian đến nơi phải sau thời gian khởi hành!".equals(e.getMessage()));

        input.put("arrivalTime", existing.getDepartureTime().plusHours(4).toString());
        graphQl(admin()).document(SAVE_TRIP).variable("in", input).execute()
                .errors().expect(e -> e.getMessage().startsWith("Xe "));
    }

    @Test
    void deleteTrip_withBookedTickets_rejected() {
        Trip trip = createTrip();
        createPaidTicket(trip, "A01");
        graphQl(admin()).document("mutation($id: ID!) { deleteTrip(id: $id) }").variable("id", trip.getId()).execute()
                .errors().expect(e -> e.getMessage().contains("vé đã đặt"));
    }

    @Test
    void adminOps_asEmployee_forbidden() {
        graphQl(tokenFor("nhanvien")).document(SAVE_BUS)
                .variable("in", Map.of("licensePlate", "51B-NV-001", "busName", "Xe", "seatCount", 40)).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);

        graphQl(tokenFor("nhanvien")).document(DASHBOARD).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
    }

    @Test
    void users_paginates_10PerPage() {
        for (int i = 0; i < 12; i++) {
            registerCustomer("page_" + UUID.randomUUID().toString().substring(0, 8), "matkhau1");
        }
        long total = userRepository.count();
        int expectedPages = (int) Math.ceil(total / 10.0);

        graphQl(admin()).document("query { users(role: \"ALL\", page: 2) { items { id } page totalPages } }").execute()
                .path("users.totalPages").entity(Integer.class).isEqualTo(expectedPages)
                .path("users.items").entityList(Object.class).hasSize((int) Math.min(10, total - 10));

        graphQl(admin()).document("query { users(role: \"ALL\", page: 0) { page } }").execute()
                .path("users.page").entity(Integer.class).isEqualTo(1);
    }

    @Test
    void toggleUserStatus_self_rejected() {
        User admin = userRepository.findByUsername("admin").orElseThrow();
        graphQl(admin()).document("mutation($id: ID!) { toggleUserStatus(id: $id) { status } }")
                .variable("id", admin.getId()).execute()
                .errors().expect(e -> "Không thể tự khóa tài khoản đang đăng nhập!".equals(e.getMessage()));
    }

    @Test
    void dashboard_countsNetRevenueAccuratelyAcrossPaidPendingAndRefunds() {
        var beforeResp = graphQl(admin()).document(DASHBOARD).execute();
        double beforeNet = beforeResp.path("dashboard.totalRevenue").entity(Double.class).get();
        double beforeGross = beforeResp.path("dashboard.grossPaidRevenue").entity(Double.class).get();
        double beforeTotalRefund = beforeResp.path("dashboard.totalRefundAmount").entity(Double.class).get();
        double beforePendingRefund = beforeResp.path("dashboard.pendingRefundAmount").entity(Double.class).get();
        double beforeCompletedRefund = beforeResp.path("dashboard.completedRefundAmount").entity(Double.class).get();
        int beforePendingCount = beforeResp.path("dashboard.pendingRefundCount").entity(Integer.class).get();

        // Chuyến >= 24h (giá 200.000đ) và chuyến 4h-<24h (giá 200.000đ)
        Trip trip48h = createTripAt(nowVn().plusHours(48), new BigDecimal("200000"));
        Trip trip12h = createTripAt(nowVn().plusHours(12), new BigDecimal("200000"));

        // 1. Vé PAID chưa hủy: +200.000 thu, +0 hoàn => +200.000 doanh thu thực
        createPaidTicket(trip48h, "A01");

        // 2. Vé PENDING chưa thanh toán: +0 thu, +0 hoàn => +0 doanh thu thực
        User customer = userRepository.findByUsername("khachhang").orElseThrow();
        ticketService.bookSeatsOnline(trip48h, customer, "Khách Pending", "0909111222", "p@mail.com", List.of("A02"));

        // 3. Vé PAID hủy >= 24h (REFUND_PENDING, hoàn 100% = 200.000): +200.000 thu, +200.000 chờ hoàn => +0 doanh thu thực
        Ticket refund100 = createPaidTicket(trip48h, "A03");
        ticketService.cancelTicket(refund100.getId());

        // 4. Vé PAID hủy 4h-<24h (REFUNDED, hoàn 70% = 140.000, giữ 30% = 60.000): +200.000 thu, +140.000 đã hoàn => +60.000 doanh thu thực
        Ticket refund70 = createPaidTicket(trip12h, "A04");
        ticketService.cancelTicket(refund70.getId());
        ticketService.confirmRefund(refund70.getId(), "Quản Trị Viên", "FT-TEST-001");

        var afterResp = graphQl(admin()).document(DASHBOARD).execute();
        afterResp.path("dashboard.grossPaidRevenue").entity(Double.class)
                .satisfies(v -> assertThat(v - beforeGross).isEqualTo(600000.0));
        afterResp.path("dashboard.pendingRefundAmount").entity(Double.class)
                .satisfies(v -> assertThat(v - beforePendingRefund).isEqualTo(200000.0));
        afterResp.path("dashboard.completedRefundAmount").entity(Double.class)
                .satisfies(v -> assertThat(v - beforeCompletedRefund).isEqualTo(140000.0));
        afterResp.path("dashboard.totalRefundAmount").entity(Double.class)
                .satisfies(v -> assertThat(v - beforeTotalRefund).isEqualTo(340000.0));
        afterResp.path("dashboard.totalRevenue").entity(Double.class)
                .satisfies(v -> assertThat(v - beforeNet).isEqualTo(260000.0));
        afterResp.path("dashboard.pendingRefundCount").entity(Integer.class)
                .satisfies(v -> assertThat(v - beforePendingCount).isEqualTo(1));
        afterResp.path("dashboard.dailyRevenue").entityList(Object.class).hasSize(14);
        afterResp.path("dashboard.monthlyRevenue").entityList(Object.class).hasSize(12);
    }
}
