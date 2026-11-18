package com.sgu.busticket.controller;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String showLoginForm() {
        return "auth/login";
    }

    @PostMapping("/login")
    public String processLogin(@RequestParam String username,
                               @RequestParam String password,
                               HttpSession session,
                               Model model) {
        User user = userService.authenticate(username, password);
        if (user == null) {
            model.addAttribute("error", "Tên đăng nhập hoặc mật khẩu không chính xác!");
            return "auth/login";
        }

        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            model.addAttribute("error", "Tài khoản này đã bị khóa bởi Quản trị viên. Vui lòng liên hệ bộ phận hỗ trợ!");
            return "auth/login";
        }

        session.setAttribute("currentUser", user);

        if ("ADMIN".equals(user.getRole())) {
            return "redirect:/admin/dashboard";
        }
        return "redirect:/";
    }

    @GetMapping("/register")
    public String showRegisterForm(Model model) {
        model.addAttribute("user", new User());
        return "auth/register";
    }

    @PostMapping("/register")
    public String processRegister(@ModelAttribute("user") User user,
                                  @RequestParam String confirmPassword,
                                  Model model) {
        if (user.getPassword() == null || user.getPassword().length() < 6) {
            model.addAttribute("error", "Mật khẩu phải có tối thiểu 6 ký tự!");
            return "auth/register";
        }

        if (!user.getPassword().equals(confirmPassword)) {
            model.addAttribute("error", "Mật khẩu xác nhận không khớp!");
            return "auth/register";
        }

        boolean created = userService.registerCustomer(user);
        if (!created) {
            model.addAttribute("error", "Tên đăng nhập đã tồn tại, vui lòng chọn tên khác!");
            return "auth/register";
        }
        return "redirect:/login?registered=true";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login?logout=true";
    }

    @GetMapping("/access-denied")
    public String accessDenied() {
        return "auth/access-denied";
    }
}