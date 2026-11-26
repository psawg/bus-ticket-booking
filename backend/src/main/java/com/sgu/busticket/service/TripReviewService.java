package com.sgu.busticket.service;

import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.TripReview;
import com.sgu.busticket.repository.TicketRepository;
import com.sgu.busticket.repository.TripReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class TripReviewService {

    private final TripReviewRepository tripReviewRepository;
    private final TicketRepository ticketRepository;

    public TripReviewService(TripReviewRepository tripReviewRepository, TicketRepository ticketRepository) {
        this.tripReviewRepository = tripReviewRepository;
        this.ticketRepository = ticketRepository;
    }

    // Khách chỉ được đánh giá vé của chính mình và chỉ sau khi đã lên xe (CHECKED_IN), mỗi vé 1 lần
    @Transactional
    public TripReview submitReview(Long ticketId, Long userId, int rating, String comment) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé #" + ticketId));

        if (ticket.getUser() == null || !ticket.getUser().getId().equals(userId)) {
            throw new IllegalStateException("Bạn không có quyền đánh giá vé này!");
        }
        if (!"CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            throw new IllegalStateException("Chỉ có thể đánh giá sau khi đã hoàn thành chuyến đi (đã lên xe)!");
        }
        if (tripReviewRepository.existsByTicketId(ticketId)) {
            throw new IllegalStateException("Vé này đã được đánh giá rồi!");
        }
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Số sao đánh giá phải từ 1 đến 5!");
        }

        TripReview review = new TripReview();
        review.setTicket(ticket);
        review.setTrip(ticket.getTrip());
        review.setUser(ticket.getUser());
        review.setRating(rating);
        review.setComment((comment != null && !comment.isBlank()) ? comment.trim() : null);
        review.setCreatedAt(LocalDateTime.now());
        return tripReviewRepository.save(review);
    }

    public Map<Long, TripReview> getReviewsByTicketIds(Collection<Long> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, TripReview> map = new HashMap<>();
        for (TripReview review : tripReviewRepository.findByTicketIdIn(ticketIds)) {
            map.put(review.getTicket().getId(), review);
        }
        return map;
    }

    public static class RouteRating {
        public final double average;
        public final long count;

        public RouteRating(double average, long count) {
            this.average = average;
            this.count = count;
        }
    }

    public Map<Long, RouteRating> getAverageRatingByRouteIds(Collection<Long> routeIds) {
        if (routeIds == null || routeIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RouteRating> map = new HashMap<>();
        List<Object[]> rows = tripReviewRepository.aggregateByRouteIds(routeIds);
        for (Object[] row : rows) {
            Long routeId = (Long) row[0];
            Double avg = (Double) row[1];
            Long count = (Long) row[2];
            map.put(routeId, new RouteRating(avg != null ? avg : 0.0, count != null ? count : 0L));
        }
        return map;
    }
}
