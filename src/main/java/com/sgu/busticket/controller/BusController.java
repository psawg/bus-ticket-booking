package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.service.BusService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/buses")
public class BusController {

    private final BusService busService;

    public BusController(BusService busService) {
        this.busService = busService;
    }

    @GetMapping
    public String listBuses(Model model) {
        model.addAttribute("buses", busService.getAllBuses());
        return "bus/list";
    }

    @GetMapping({"/add", "/new"})
    public String showAddForm(Model model) {
        model.addAttribute("bus", new Bus());
        return "bus/form";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Bus bus = busService.getBusById(id);
        if (bus == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy thông tin xe!");
            return "redirect:/buses";
        }
        model.addAttribute("bus", bus);
        return "bus/form";
    }

    @PostMapping("/save")
    public String saveBus(@ModelAttribute Bus bus,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        if (bus.getLicensePlate() == null || bus.getLicensePlate().trim().isEmpty()) {
            model.addAttribute("errorMessage", "Biển số xe không được để trống!");
            return "bus/form";
        }
        if (bus.getBusName() == null || bus.getBusName().trim().isEmpty()) {
            model.addAttribute("errorMessage", "Tên nhà xe / dòng xe không được để trống!");
            return "bus/form";
        }
        if (bus.getSeatCount() == null || bus.getSeatCount() < 4 || bus.getSeatCount() > 100) {
            model.addAttribute("errorMessage", "Số lượng ghế phải nằm trong khoảng từ 4 đến 100 ghế!");
            return "bus/form";
        }

        String cleanPlate = bus.getLicensePlate().trim().toUpperCase();
        boolean duplicatePlate = busService.getAllBuses().stream()
                .anyMatch(b -> b.getLicensePlate() != null
                        && b.getLicensePlate().trim().equalsIgnoreCase(cleanPlate)
                        && (bus.getId() == null || !bus.getId().equals(b.getId())));

        if (duplicatePlate) {
            model.addAttribute("errorMessage", "Biển số xe '" + cleanPlate + "' đã tồn tại trong hệ thống!");
            return "bus/form";
        }

        bus.setLicensePlate(cleanPlate);
        bus.setBusName(bus.getBusName().trim());
        busService.saveBus(bus);
        redirectAttributes.addFlashAttribute("successMessage", "Lưu thông tin xe thành công!");
        return "redirect:/buses";
    }

    @GetMapping("/delete/{id}")
    public String deleteBus(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            busService.deleteBus(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa xe khỏi hệ thống!");
        } catch (DataIntegrityViolationException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Không thể xóa xe này vì đang được phân công cho chuyến xe!");
        }
        return "redirect:/buses";
    }
}