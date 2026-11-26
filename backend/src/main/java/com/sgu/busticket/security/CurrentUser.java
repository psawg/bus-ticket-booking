package com.sgu.busticket.security;

import com.sgu.busticket.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;

@Component
public class CurrentUser {

    public Optional<User> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof User user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public User requireLogin() {
        return current().orElseThrow(() -> new UnauthenticatedException("Vui lòng đăng nhập để tiếp tục!"));
    }

    public User requireRole(String... roles) {
        User user = requireLogin();
        if (Arrays.stream(roles).noneMatch(role -> role.equals(user.getRole()))) {
            throw new SecurityException("Bạn không có quyền thực hiện thao tác này!");
        }
        return user;
    }
}
