package com.sgu.busticket.security;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.service.UserService;
import org.springframework.stereotype.Service;

import java.util.UUID;

// Đăng nhập Google: chỉ dùng lại tài khoản đã gắn với đúng tài khoản Google đó (googleId = "sub").
// Không tự liên kết theo username/email của tài khoản thường, vì 2 trường này người dùng tự khai, không được xác minh
// -> nếu liên kết theo email, ai cũng có thể đăng ký trước bằng Gmail của người khác để chiếm phiên đăng nhập Google của họ.
@Service
public class GoogleUserProvisioner {

    private static final int USERNAME_MAX_LENGTH = 50;

    private final UserRepository userRepository;
    private final UserService userService;

    public GoogleUserProvisioner(UserRepository userRepository, UserService userService) {
        this.userRepository = userRepository;
        this.userService = userService;
    }

    public User provision(String googleId, String email, String fullName) {
        if (googleId == null || googleId.isBlank() || email == null || email.isBlank()) {
            throw new IllegalArgumentException("Tài khoản Google không cung cấp email!");
        }
        String cleanEmail = email.trim().toLowerCase();
        User user = userRepository.findByGoogleId(googleId)
                .orElseGet(() -> createCustomer(googleId, cleanEmail, fullName));

        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            throw new SecurityException("Tài khoản này đã bị khóa bởi Quản trị viên. Vui lòng liên hệ bộ phận hỗ trợ!");
        }
        return user;
    }

    private User createCustomer(String googleId, String email, String fullName) {
        User user = new User();
        user.setUsername(availableUsername(email));
        // Mật khẩu ngẫu nhiên: tài khoản Google chỉ đăng nhập qua Google, không đoán được mật khẩu
        user.setPassword(userService.hashPassword(UUID.randomUUID().toString()));
        user.setFullName(fullName == null || fullName.isBlank() ? email.substring(0, email.indexOf('@')) : fullName.trim());
        user.setEmail(email);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user.setGoogleId(googleId);
        return userRepository.save(user);
    }

    // Username = email; nếu đã bị tài khoản khác dùng thì thêm hậu tố ngẫu nhiên để không đụng tài khoản đó
    private String availableUsername(String email) {
        String candidate = truncate(email);
        while (userRepository.existsByUsername(candidate)) {
            String suffix = "_" + UUID.randomUUID().toString().substring(0, 6);
            candidate = truncate(email.substring(0, Math.min(email.length(), USERNAME_MAX_LENGTH - suffix.length())) + suffix);
        }
        return candidate;
    }

    private static String truncate(String value) {
        return value.length() > USERNAME_MAX_LENGTH ? value.substring(0, USERNAME_MAX_LENGTH) : value;
    }
}
