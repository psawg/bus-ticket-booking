package com.sgu.busticket.repository;

import com.sgu.busticket.entity.TripReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripReviewRepository extends JpaRepository<TripReview, Long> {

    boolean existsByTicketId(Long ticketId);

    List<TripReview> findByTicketIdIn(Collection<Long> ticketIds);

    Optional<TripReview> findByTicketId(Long ticketId);

    List<TripReview> findByTrip_Route_IdOrderByCreatedAtDesc(Long routeId);

    @Query("select r.trip.route.id as routeId, avg(r.rating) as avgRating, count(r) as cnt " +
            "from TripReview r where r.trip.route.id in :routeIds group by r.trip.route.id")
    List<Object[]> aggregateByRouteIds(@Param("routeIds") Collection<Long> routeIds);
}
