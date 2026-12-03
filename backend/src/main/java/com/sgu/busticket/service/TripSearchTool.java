package com.sgu.busticket.service;

import com.sgu.busticket.config.ImageHelper;
import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Trip;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class TripSearchTool {

    static final int MAX_RESULTS = 10;

    public record TripOption(String departure, String destination, String departureTime, String arrivalTime,
                              BigDecimal price, String busType, int availableSeats) {
    }

    private final TripSearchService tripSearchService;
    private final TicketService ticketService;
    private final ImageHelper imageHelper;
    private final Clock clock;

    public TripSearchTool(TripSearchService tripSearchService, TicketService ticketService, ImageHelper imageHelper) {
        this(tripSearchService, ticketService, imageHelper, Clock.system(TimeConfig.VIETNAM_ZONE));
    }

    @Autowired
    public TripSearchTool(TripSearchService tripSearchService, TicketService ticketService, ImageHelper imageHelper, Clock clock) {
        this.tripSearchService = tripSearchService;
        this.ticketService = ticketService;
        this.imageHelper = imageHelper;
        this.clock = clock;
    }

    @Tool(description = "Tìm các chuyến xe khách đang mở bán theo điểm đi, điểm đến, ngày khởi hành (yyyy-MM-dd). " +
            "Chỉ trả về thông tin công khai của chuyến xe (giờ, giá, loại xe, số ghế trống) — không có thông tin khách hàng nào.")
    public List<TripOption> searchTrips(
            @ToolParam(description = "Điểm đi, ví dụ 'Hồ Chí Minh'", required = false) String departure,
            @ToolParam(description = "Điểm đến, ví dụ 'Đà Lạt'", required = false) String destination,
            @ToolParam(description = "Ngày khởi hành dạng yyyy-MM-dd (để null/rỗng nếu khách không nêu ngày cụ thể hoặc hỏi bất kỳ ngày nào)", required = false) String departureDate) {
        List<Trip> trips = tripSearchService.search(departure, destination, departureDate, null, null, "time_asc");
        LocalDateTime now = LocalDateTime.now(clock);
        return trips.stream()
                .filter(t -> t.getDepartureTime() != null && t.getDepartureTime().isAfter(now))
                .limit(MAX_RESULTS)
                .map(this::toOption)
                .toList();
    }

    private TripOption toOption(Trip trip) {
        int capacity = (trip.getBus() != null && trip.getBus().getSeatCount() != null)
                ? trip.getBus().getSeatCount() : 40;
        long booked = ticketService.countBookedSeats(trip.getId());
        int available = (int) Math.max(0, capacity - booked);
        String busType = trip.getBus() != null ? imageHelper.busTypeCode(trip.getBus().getBusName()) : "";

        return new TripOption(
                trip.getRoute() != null ? trip.getRoute().getDeparture() : "",
                trip.getRoute() != null ? trip.getRoute().getDestination() : "",
                String.valueOf(trip.getDepartureTime()),
                String.valueOf(trip.getArrivalTime()),
                trip.getPrice(),
                busType,
                available
        );
    }
}
