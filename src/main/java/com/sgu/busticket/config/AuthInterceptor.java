package com.sgu.busticket.config;

import com.sgu.busticket.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("currentUser") : null;
        String uri = request.getRequestURI();

        // 1. Chưa đăng nhập mà vào các trang nội bộ -> chuyển về trang login
        if (currentUser == null) {
            response.sendRedirect("/login?required=true");
            return false;
        }

        // 2. Các đường dẫn quản trị chỉ dành cho ADMIN
        if (uri.startsWith("/buses") || uri.startsWith("/routes") || uri.startsWith("/trips") || uri.startsWith("/admin")) {
            if (!"ADMIN".equals(currentUser.getRole())) {
                response.sendRedirect("/access-denied");
                return false;
            }
        }

        // 3. Các đường dẫn nhân viên dành cho EMPLOYEE hoặc ADMIN
        if (uri.startsWith("/employee")) {
            if (!"EMPLOYEE".equals(currentUser.getRole()) && !"ADMIN".equals(currentUser.getRole())) {
                response.sendRedirect("/access-denied");
                return false;
            }
        }

        return true;
    }
}