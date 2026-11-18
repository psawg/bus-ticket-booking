package com.sgu.busticket.controller;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/profile")
public class ProfileController {

    private final UserService userService;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String showProfile(HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("currentUser");
        if (sessionUser == null) {
            return "redirect:/login?required=true";
        }

        User freshUser = userService.getUserById(sessionUser.getId());
        if (freshUser == null) {
            freshUser = sessionUser;
        }
        model.addAttribute("user", freshUser);
        return "auth/profile";
    }

    @PostMapping("/update")
    public String updateProfile(@ModelAttribute("user") User formUser,
                                HttpSession session,
                                RedirectAttributes redirectAttributes) {
        User sessionUser = (User) session.getAttribute("currentUser");
        if (sessionUser == null) {
            return "redirect:/login?required=true";
        }

        User dbUser = userService.getUserById(sessionUser.getId());
        if (dbUser != null) {
            dbUser.setFullName(formUser.getFullName().trim());
            dbUser.setPhone(formUser.getPhone() != null ? formUser.getPhone().trim() : null);
            dbUser.setEmail(formUser.getEmail() != null ? formUser.getEmail().trim() : null);
            dbUser.setGender(formUser.getGender());
            dbUser.setDateOfBirth(formUser.getDateOfBirth());
            dbUser.setAddress(formUser.getAddress() != null ? formUser.getAddress().trim() : null);

            userService.saveUser(dbUser);
            session.setAttribute("currentUser", dbUser);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thông tin hồ sơ thành công!");
        }
        return "redirect:/profile";
    }

    @PostMapping("/change-password")
    public String changePassword(@RequestParam String currentPassword,
                                 @RequestParam String newPassword,
                                 @RequestParam String confirmPassword,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        User sessionUser = (User) session.getAttribute("currentUser");
        if (sessionUser == null) {
            return "redirect:/login?required=true";
        }

        User dbUser = userService.getUserById(sessionUser.getId());
        if (dbUser == null) {
            return "redirect:/login";
        }

        if (!dbUser.getPassword().equals(userService.hashPassword(currentPassword))) {
            redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu hiện tại không chính xác!");
            return "redirect:/profile";
        }

        if (newPassword == null || newPassword.length() < 6) {
            redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu mới phải có ít nhất 6 ký tự!");
            return "redirect:/profile";
        }

        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu mới xác nhận không khớp!");
            return "redirect:/profile";
        }

        dbUser.setPassword(userService.hashPassword(newPassword));
        userService.saveUser(dbUser);
        session.setAttribute("currentUser", dbUser);
        redirectAttributes.addFlashAttribute("successMessage", "Đổi mật khẩu thành công!");
        return "redirect:/profile";
    }
}