package com.sgu.busticket.service;

import com.sgu.busticket.config.ImageHelper;
import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Trip;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class TripSearchService {

    private final TripService tripService;
    private final ImageHelper imageHelper;
    private final Clock clock;

    public TripSearchService(TripService tripService, ImageHelper imageHelper) {
        this(tripService, imageHelper, Clock.system(TimeConfig.VIETNAM_ZONE));
    }

    @Autowired
    public TripSearchService(TripService tripService, ImageHelper imageHelper, Clock clock) {
        this.tripService = tripService;
        this.imageHelper = imageHelper;
        this.clock = clock;
    }

    public List<Trip> search(String departure, String destination, String departureDate,
                              String busType, String timeSlot, String sortBy) {
        List<Trip> trips = new ArrayList<>(tripService.getAllTrips());

        if (departure != null && !departure.trim().isEmpty()) {
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && matchesKeyword(t.getRoute().getDeparture(), departure))
                    .collect(Collectors.toList());
        }

        if (destination != null && !destination.trim().isEmpty()) {
            trips = trips.stream()
                    .filter(t -> t.getRoute() != null && matchesKeyword(t.getRoute().getDestination(), destination))
                    .collect(Collectors.toList());
        }

        if (departureDate != null && !departureDate.trim().isEmpty()) {
            LocalDate targetDate = LocalDate.parse(departureDate.trim());
            trips = trips.stream()
                    .filter(t -> t.getDepartureTime() != null && t.getDepartureTime().toLocalDate().equals(targetDate))
                    .collect(Collectors.toList());
        }

        if (busType != null && !busType.trim().isEmpty() && !"ALL".equalsIgnoreCase(busType)) {
            trips = trips.stream()
                    .filter(t -> t.getBus() != null && imageHelper.busTypeCode(t.getBus().getBusName()).equalsIgnoreCase(busType.trim()))
                    .collect(Collectors.toList());
        }

        if (timeSlot != null && !timeSlot.trim().isEmpty() && !"ALL".equalsIgnoreCase(timeSlot)) {
            trips = trips.stream()
                    .filter(t -> imageHelper.matchesTimeSlot(t.getDepartureTime(), timeSlot.trim()))
                    .collect(Collectors.toList());
        }

        String sort = (sortBy != null) ? sortBy : "time_asc";
        switch (sort) {
            case "price_asc":
                trips.sort(Comparator.comparing(Trip::getPrice, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
            case "price_desc":
                trips.sort(Comparator.comparing(Trip::getPrice, Comparator.nullsLast(Comparator.reverseOrder())));
                break;
            default:
                // Ưu tiên các chuyến sắp khởi hành (>= hiện tại) lên đầu Trang 1 trước các chuyến lịch sử đã chạy
                LocalDateTime now = LocalDateTime.now(clock);
                trips.sort(Comparator
                        .comparing((Trip t) -> t.getDepartureTime() == null || t.getDepartureTime().isBefore(now))
                        .thenComparing(Trip::getDepartureTime, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
        }

        return trips;
    }

    private static final Map<String, String> CITY_ALIASES = Map.ofEntries(
            Map.entry("hcm", "ho chi minh"),
            Map.entry("tphcm", "ho chi minh"),
            Map.entry("sg", "ho chi minh"),
            Map.entry("saigon", "ho chi minh"),
            Map.entry("dl", "da lat"),
            Map.entry("dlat", "da lat"),
            Map.entry("nt", "nha trang"),
            Map.entry("ntrang", "nha trang"),
            Map.entry("hn", "ha noi"),
            Map.entry("hnoi", "ha noi"),
            Map.entry("dn", "da nang"),
            Map.entry("dnang", "da nang"),
            Map.entry("sp", "sapa"),
            Map.entry("vt", "vung tau"),
            Map.entry("ct", "can tho"),
            Map.entry("pt", "phan thiet"),
            Map.entry("qn", "quy nhon"),
            Map.entry("bmt", "buon ma thuot")
    );

    private boolean matchesKeyword(String source, String keyword) {
        if (source == null || keyword == null) return false;

        String cleanSource = normalizeText(source);
        String cleanKeyword = normalizeText(keyword);
        String compactKeyword = cleanKeyword.replace(" ", "");
        if (compactKeyword.isEmpty()) return false;

        // 1. Kiểm tra theo từ điển tên gọi / viết tắt đặc biệt
        String mappedKeyword = CITY_ALIASES.get(compactKeyword);
        if (mappedKeyword != null && cleanSource.contains(mappedKeyword)) {
            return true;
        }

        // 2. Khớp gần đúng (có dấu cách hoặc viết dính liền không dấu cách: "dalat", "sa pa")
        String compactSource = cleanSource.replace(" ", "");
        if (cleanSource.contains(cleanKeyword) || compactSource.contains(compactKeyword)) {
            return true;
        }

        // 3. Tự động khớp chữ cái đầu cho mọi tỉnh thành (từ 2 ký tự trở lên: "dl", "nt", "pr", "cm"...)
        if (compactKeyword.length() >= 2) {
            String sourceWithoutPrefix = cleanSource.replaceFirst("^(tp|thanh pho|tinh|thi xa)\\s+", "");
            String initialsFull = extractInitials(cleanSource);
            String initialsShort = extractInitials(sourceWithoutPrefix);
            return initialsFull.equals(compactKeyword) || initialsShort.equals(compactKeyword);
        }

        return false;
    }

    private String extractInitials(String text) {
        StringBuilder sb = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (!word.isEmpty()) {
                sb.append(word.charAt(0));
            }
        }
        return sb.toString();
    }

    private String normalizeText(String input) {
        String lower = input.trim().toLowerCase(Locale.ROOT)
                .replace("đ", "d")
                .replaceAll("[.,\\-]", " ")
                .replaceAll("\\s+", " ");
        String normalized = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
