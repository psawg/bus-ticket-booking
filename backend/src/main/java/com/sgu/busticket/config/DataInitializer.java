package com.sgu.busticket.config;

import com.sgu.busticket.entity.Promotion;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.PromotionRepository;
import com.sgu.busticket.repository.TicketRepository;
import com.sgu.busticket.repository.TripRepository;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.service.UserService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final UserService userService;
    private final TripRepository tripRepository;
    private final TicketRepository ticketRepository;
    private final PromotionRepository promotionRepository;

    public DataInitializer(UserRepository userRepository,
                           UserService userService,
                           TripRepository tripRepository,
                           TicketRepository ticketRepository,
                           PromotionRepository promotionRepository) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.tripRepository = tripRepository;
        this.ticketRepository = ticketRepository;
        this.promotionRepository = promotionRepository;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() == 0) {
            User admin = new User(null, "admin", userService.hashPassword("123456"),
                    "Quản Trị Viên SGU", "0901000001", "admin@sgu.edu.vn", "ADMIN", "ACTIVE",
                    "Nam", LocalDate.of(1990, 1, 1), "273 An Dương Vương, Q.5, TP.HCM",
                    "QL-001", "079090000001", "Ban Quản Trị", "Trụ sở chính SGU", null);
            userRepository.save(admin);

            User staff = new User(null, "nhanvien", userService.hashPassword("123456"),
                    "Trần Minh Điều Hành", "0901000002", "staff@sgu.edu.vn", "EMPLOYEE", "ACTIVE",
                    "Nam", LocalDate.of(1996, 5, 15), "Quận Bình Thạnh, TP.HCM",
                    "NV-001", "079096001234", "Điều hành & Soát vé", "Bến xe Miền Đông", null);
            userRepository.save(staff);

            User customer = new User(null, "khachhang", userService.hashPassword("123456"),
                    "Nguyễn Văn Khách", "0901000003", "customer@gmail.com", "CUSTOMER", "ACTIVE",
                    "Nam", LocalDate.of(2002, 8, 20), "Quận 5, TP. Hồ Chí Minh",
                    null, null, null, null, null);
            userRepository.save(customer);
        } else {
            userRepository.findByUsername("nhanvien").ifPresent(staff -> {
                if (staff.getEmployeeCode() == null || staff.getEmployeeCode().isEmpty()) {
                    staff.setEmployeeCode("NV-001");
                    staff.setCccd("079096001234");
                    staff.setDepartment("Điều hành & Soát vé");
                    staff.setWorkingStation("Bến xe Miền Đông");
                    staff.setStatus("ACTIVE");
                    userRepository.save(staff);
                }
            });
        }

        if (ticketRepository.count() == 0) {
            List<Trip> trips = tripRepository.findAll();
            User customer = userRepository.findByUsername("khachhang").orElse(null);

            if (!trips.isEmpty()) {
                Trip firstTrip = trips.get(0);
                ticketRepository.save(buildSampleTicket("SGU-1001", customer, firstTrip, "Nguyễn Văn Khách", "0901000003", "A01", "BOOKED", LocalDateTime.now().minusHours(3), null));
                ticketRepository.save(buildSampleTicket("SGU-1002", null, firstTrip, "Trần Thị Minh Thư", "0912345678", "A02", "CHECKED_IN", LocalDateTime.now().minusHours(5), "Trần Minh Điều Hành"));

                if (trips.size() > 1) {
                    Trip secondTrip = trips.get(1);
                    ticketRepository.save(buildSampleTicket("SGU-1003", customer, secondTrip, "Nguyễn Văn Khách", "0901000003", "B04", "BOOKED", LocalDateTime.now().minusHours(1), null));
                    ticketRepository.save(buildSampleTicket("SGU-1004", null, secondTrip, "Lê Hoàng Nam", "0987654321", "B05", "BOOKED", LocalDateTime.now().minusMinutes(30), null));
                }
            }
        }

        if (promotionRepository.count() == 0) {
            Promotion welcome = new Promotion();
            welcome.setCode("WELCOME10");
            welcome.setName("Khuyến mãi khách mới");
            welcome.setDescription("Giảm 10% cho đơn từ 200.000đ");
            welcome.setDiscountType("PERCENT");
            welcome.setDiscountValue(new BigDecimal("10.00"));
            welcome.setMinOrderAmount(new BigDecimal("200000.00"));
            welcome.setMaxDiscountAmount(new BigDecimal("100000.00"));
            welcome.setActive(true);
            promotionRepository.save(welcome);
        }
    }

    private Ticket buildSampleTicket(String code, User user, Trip trip, String name, String phone,
                                     String seat, String status, LocalDateTime bookingTime, String checkedInBy) {
        Ticket t = new Ticket();
        t.setTicketCode(code);
        t.setUser(user);
        t.setTrip(trip);
        t.setPassengerName(name);
        t.setPassengerPhone(phone);
        t.setPassengerEmail(user != null ? user.getEmail() : null);
        t.setSeatNumber(seat);
        t.setTotalPrice(trip.getPrice());
        t.setStatus(status);
        t.setBookingTime(bookingTime);
        t.setCheckedInBy(checkedInBy);
        t.setBookingChannel("ONLINE");
        t.setPaymentMethod("QR_BANK");
        t.setPaymentStatus("PAID");
        t.setPaidAt(bookingTime);
        return t;
    }
}