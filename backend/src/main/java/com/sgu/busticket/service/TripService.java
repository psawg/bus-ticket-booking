package com.sgu.busticket.service;

import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.repository.TripRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final TicketService ticketService;

    public TripService(TripRepository tripRepository, TicketService ticketService) {
        this.tripRepository = tripRepository;
        this.ticketService = ticketService;
    }

    public List<Trip> getAllTrips() {
        return tripRepository.findAll();
    }

    public Trip getTripById(Long id) {
        return tripRepository.findById(id).orElse(null);
    }

    public Trip saveTrip(Trip trip) {
        return tripRepository.save(trip);
    }

    public void deleteTrip(Long id) {
        tripRepository.deleteById(id);
    }

    public Trip validateAndSave(Trip trip) {
        if (trip.getRoute() == null || trip.getRoute().getId() == null) {
            throw new IllegalArgumentException("Vui lòng chọn tuyến đường!");
        }
        if (trip.getBus() == null || trip.getBus().getId() == null) {
            throw new IllegalArgumentException("Vui lòng chọn xe phụ trách!");
        }
        if (trip.getDepartureTime() == null || trip.getArrivalTime() == null) {
            throw new IllegalArgumentException("Vui lòng nhập đầy đủ thời gian khởi hành và thời gian đến nơi!");
        }
        if (!trip.getArrivalTime().isAfter(trip.getDepartureTime())) {
            throw new IllegalArgumentException("Thời gian đến nơi phải sau thời gian khởi hành!");
        }
        if (trip.getPrice() == null || trip.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Giá vé phải lớn hơn 0 VNĐ!");
        }

        // Một xe không được chạy 2 chuyến chồng giờ nhau
        for (Trip existing : tripRepository.findAll()) {
            if (trip.getId() != null && trip.getId().equals(existing.getId())) {
                continue;
            }
            if (existing.getBus() != null && existing.getBus().getId().equals(trip.getBus().getId())
                    && existing.getDepartureTime() != null && existing.getArrivalTime() != null
                    && trip.getDepartureTime().isBefore(existing.getArrivalTime())
                    && trip.getArrivalTime().isAfter(existing.getDepartureTime())) {
                throw new IllegalArgumentException("Xe " + existing.getBus().getLicensePlate()
                        + " đã có lịch chạy chuyến #" + existing.getId()
                        + " từ " + existing.getDepartureTime() + " đến " + existing.getArrivalTime() + "!");
            }
        }
        return tripRepository.save(trip);
    }

    public void delete(Long id) {
        long bookedCount = ticketService.countBookedSeats(id);
        if (bookedCount > 0) {
            throw new IllegalStateException("Không thể xóa chuyến xe #" + id + " vì đang có " + bookedCount + " vé đã đặt!");
        }
        try {
            tripRepository.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Không thể xóa chuyến xe này vì đã phát sinh dữ liệu vé liên quan!");
        }
    }
}
