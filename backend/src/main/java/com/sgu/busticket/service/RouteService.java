package com.sgu.busticket.service;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.repository.RouteRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RouteService {

    private final RouteRepository routeRepository;

    public RouteService(RouteRepository routeRepository) {
        this.routeRepository = routeRepository;
    }

    public List<Route> getAllRoutes() {
        return routeRepository.findAll();
    }

    public Route getRouteById(Long id) {
        return routeRepository.findById(id).orElse(null);
    }

    public Route saveRoute(Route route) {
        return routeRepository.save(route);
    }

    public void deleteRoute(Long id) {
        routeRepository.deleteById(id);
    }

    public Route validateAndSave(Route route) {
        if (route.getDeparture() == null || route.getDeparture().trim().isEmpty()
                || route.getDestination() == null || route.getDestination().trim().isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập đầy đủ điểm đi và điểm đến!");
        }
        if (route.getDeparture().trim().equalsIgnoreCase(route.getDestination().trim())) {
            throw new IllegalArgumentException("Điểm khởi hành và điểm đến không được trùng nhau!");
        }
        if (route.getDistanceKm() == null || route.getDistanceKm() <= 0) {
            throw new IllegalArgumentException("Khoảng cách tuyến đường phải lớn hơn 0 km!");
        }
        route.setDeparture(route.getDeparture().trim());
        route.setDestination(route.getDestination().trim());
        return routeRepository.save(route);
    }

    public void delete(Long id) {
        try {
            routeRepository.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Không thể xóa tuyến đường này vì đang có chuyến xe hoạt động!");
        }
    }
}
