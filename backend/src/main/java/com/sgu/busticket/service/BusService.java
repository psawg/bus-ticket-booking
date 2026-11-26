package com.sgu.busticket.service;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.repository.BusRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BusService {

    private final BusRepository busRepository;

    public BusService(BusRepository busRepository) {
        this.busRepository = busRepository;
    }

    public List<Bus> getAllBuses() {
        return busRepository.findAll();
    }

    public Bus saveBus(Bus bus) {
        return busRepository.save(bus);
    }

    public void deleteBus(Long id) {
        busRepository.deleteById(id);
    }

    public Bus getBusById(Long id) {
        return busRepository.findById(id).orElse(null);
    }

    public Bus validateAndSave(Bus bus) {
        if (bus.getLicensePlate() == null || bus.getLicensePlate().trim().isEmpty()) {
            throw new IllegalArgumentException("Biển số xe không được để trống!");
        }
        if (bus.getBusName() == null || bus.getBusName().trim().isEmpty()) {
            throw new IllegalArgumentException("Tên nhà xe / dòng xe không được để trống!");
        }
        if (bus.getSeatCount() == null || bus.getSeatCount() < 4 || bus.getSeatCount() > 100) {
            throw new IllegalArgumentException("Số lượng ghế phải nằm trong khoảng từ 4 đến 100 ghế!");
        }

        String cleanPlate = bus.getLicensePlate().trim().toUpperCase();
        boolean duplicatePlate = busRepository.findAll().stream()
                .anyMatch(b -> b.getLicensePlate() != null
                        && b.getLicensePlate().trim().equalsIgnoreCase(cleanPlate)
                        && (bus.getId() == null || !bus.getId().equals(b.getId())));
        if (duplicatePlate) {
            throw new IllegalArgumentException("Biển số xe '" + cleanPlate + "' đã tồn tại trong hệ thống!");
        }

        bus.setLicensePlate(cleanPlate);
        bus.setBusName(bus.getBusName().trim());
        return busRepository.save(bus);
    }

    public void delete(Long id) {
        try {
            busRepository.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException("Không thể xóa xe này vì đang được phân công cho chuyến xe!");
        }
    }
}
