package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Bus;
import com.sgu.busticket.service.BusService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/buses")
public class BusController {

    private final BusService busService;

    public BusController(BusService busService) {
        this.busService = busService;
    }

    // Hiển thị danh sách xe
    @GetMapping
    public String listBuses(Model model) {
        model.addAttribute("buses", busService.getAllBuses());
        return "bus/list";
    }

    // Mở form thêm xe
    @GetMapping("/new")
    public String showAddForm(Model model) {
        model.addAttribute("bus", new Bus());
        return "bus/form";
    }

    // Lưu xe vào database
    @PostMapping("/save")
    public String saveBus(@ModelAttribute Bus bus) {
        busService.saveBus(bus);
        return "redirect:/buses";
    }

    // Mở form sửa xe
    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        model.addAttribute("bus", busService.getBusById(id));
        return "bus/form";
    }

    // Xóa xe
    @GetMapping("/delete/{id}")
    public String deleteBus(@PathVariable Long id) {
        busService.deleteBus(id);
        return "redirect:/buses";
    }
}