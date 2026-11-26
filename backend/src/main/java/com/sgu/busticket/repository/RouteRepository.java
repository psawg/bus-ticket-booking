package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Route;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RouteRepository extends JpaRepository<Route, Long> {
}