package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripRepository extends JpaRepository<Trip, Long> {
}