package com.sgu.busticket.controller;

import com.sgu.busticket.entity.Route;
import com.sgu.busticket.service.RouteService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/routes")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @GetMapping
    public String listRoutes(Model model) {
        model.addAttribute("routes", routeService.getAllRoutes());
        return "route/list";
    }

    @GetMapping({"/add", "/new"})
    public String showAddForm(Model model) {
        model.addAttribute("route", new Route());
        return "route/form";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Route route = routeService.getRouteById(id);
        if (route == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy tuyến đường!");
            return "redirect:/routes";
        }
        model.addAttribute("route", route);
        return "route/form";
    }

    @PostMapping("/save")
    public String saveRoute(@ModelAttribute Route route,
                            Model model,
                            RedirectAttributes redirectAttributes) {
        if (route.getDeparture() == null || route.getDeparture().trim().isEmpty()
                || route.getDestination() == null || route.getDestination().trim().isEmpty()) {
            model.addAttribute("errorMessage", "Vui lòng nhập đầy đủ điểm đi và điểm đến!");
            return "route/form";
        }
        if (route.getDeparture().trim().equalsIgnoreCase(route.getDestination().trim())) {
            model.addAttribute("errorMessage", "Điểm khởi hành và điểm đến không được trùng nhau!");
            return "route/form";
        }
        if (route.getDistanceKm() == null || route.getDistanceKm() <= 0) {
            model.addAttribute("errorMessage", "Khoảng cách tuyến đường phải lớn hơn 0 km!");
            return "route/form";
        }

        route.setDeparture(route.getDeparture().trim());
        route.setDestination(route.getDestination().trim());
        routeService.saveRoute(route);
        redirectAttributes.addFlashAttribute("successMessage", "Lưu thông tin tuyến đường thành công!");
        return "redirect:/routes";
    }

    @GetMapping("/delete/{id}")
    public String deleteRoute(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            routeService.deleteRoute(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa tuyến đường thành công!");
        } catch (DataIntegrityViolationException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Không thể xóa tuyến đường này vì đang có chuyến xe hoạt động!");
        }
        return "redirect:/routes";
    }
}