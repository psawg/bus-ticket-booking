package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    Optional<Promotion> findByCodeIgnoreCase(String code);

    List<Promotion> findAllByOrderByCreatedAtDesc();

    boolean existsByCodeIgnoreCase(String code);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Promotion p
               set p.usedCount = p.usedCount + 1
             where lower(p.code) = lower(:code)
               and p.active = true
               and (p.startsAt is null or p.startsAt <= :now)
               and (p.endsAt is null or p.endsAt >= :now)
               and (p.usageLimit is null or p.usedCount < p.usageLimit)
            """)
    int incrementUsage(@Param("code") String code, @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Promotion p
               set p.usedCount = p.usedCount - 1
             where lower(p.code) = lower(:code)
               and p.usedCount > 0
            """)
    int decrementUsage(@Param("code") String code);
}
