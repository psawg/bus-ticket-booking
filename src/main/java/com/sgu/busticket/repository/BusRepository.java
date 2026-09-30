package com.sgu.busticket.repository;

import com.sgu.busticket.entity.Bus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusRepository extends JpaRepository<Bus, Long> {
}