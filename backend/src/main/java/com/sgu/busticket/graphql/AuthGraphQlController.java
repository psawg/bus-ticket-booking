package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.security.JwtService;
import com.sgu.busticket.service.UserService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.time.LocalDate;

@Controller
public class AuthGraphQlController {

    public record AuthPayload(String token, User user) {
    }

    public record RegisterInput(String username, String password, String fullName, String phone, String email) {
    }

    public record ProfileInput(String fullName, String phone, String email, String gender,
                               String dateOfBirth, String address) {
    }

    private final UserService userService;
    private final JwtService jwtService;
    private final CurrentUser currentUser;

    public AuthGraphQlController(UserService userService, JwtService jwtService, CurrentUser currentUser) {
        this.userService = userService;
        this.jwtService = jwtService;
        this.currentUser = currentUser;
    }

    @MutationMapping
    public AuthPayload login(@Argument String username, @Argument String password) {
        User user = userService.authenticate(username, password);
        if (user == null) {
            throw new IllegalArgumentException("Tên đăng nhập hoặc mật khẩu không chính xác!");
        }
        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            throw new IllegalStateException("Tài khoản này đã bị khóa bởi Quản trị viên. Vui lòng liên hệ bộ phận hỗ trợ!");
        }
        return new AuthPayload(jwtService.generateToken(user), user);
    }

    @MutationMapping
    public AuthPayload register(@Argument RegisterInput input) {
        if (input.username() == null || input.username().isBlank()
                || input.fullName() == null || input.fullName().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập đầy đủ họ tên và tên đăng nhập!");
        }
        if (input.username().trim().length() > 50) {
            throw new IllegalArgumentException("Tên đăng nhập tối đa 50 ký tự!");
        }
        if (input.password() == null || input.password().length() < 6) {
            throw new IllegalArgumentException("Mật khẩu phải có tối thiểu 6 ký tự!");
        }

        User user = new User();
        user.setUsername(input.username());
        user.setPassword(input.password());
        user.setFullName(input.fullName().trim());
        user.setPhone(input.phone());
        user.setEmail(input.email());
        if (!userService.registerCustomer(user)) {
            throw new IllegalArgumentException("Tên đăng nhập đã tồn tại, vui lòng chọn tên khác!");
        }
        return new AuthPayload(jwtService.generateToken(user), user);
    }

    @QueryMapping
    public User me() {
        return currentUser.current().orElse(null);
    }

    // Tài khoản tạo qua Google có mật khẩu ngẫu nhiên -> frontend ẩn form đổi mật khẩu
    @SchemaMapping(typeName = "User", field = "googleAccount")
    public boolean googleAccount(User user) {
        return user.getGoogleId() != null;
    }

    @MutationMapping
    public User updateProfile(@Argument ProfileInput input) {
        User dbUser = userService.getUserById(currentUser.requireLogin().getId());
        if (input.fullName() == null || input.fullName().isBlank()) {
            throw new IllegalArgumentException("Họ tên không được để trống!");
        }
        dbUser.setFullName(input.fullName().trim());
        dbUser.setPhone(trimOrNull(input.phone()));
        dbUser.setEmail(trimOrNull(input.email()));
        dbUser.setGender(trimOrNull(input.gender()));
        dbUser.setDateOfBirth(input.dateOfBirth() == null || input.dateOfBirth().isBlank()
                ? null : LocalDate.parse(input.dateOfBirth().trim()));
        dbUser.setAddress(trimOrNull(input.address()));
        userService.saveUser(dbUser);
        return dbUser;
    }

    @MutationMapping
    public boolean changePassword(@Argument String currentPassword, @Argument String newPassword) {
        User dbUser = userService.getUserById(currentUser.requireLogin().getId());
        if (!userService.matchesPassword(currentPassword, dbUser.getPassword())) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không chính xác!");
        }
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("Mật khẩu mới phải có ít nhất 6 ký tự!");
        }
        dbUser.setPassword(userService.hashPassword(newPassword));
        userService.saveUser(dbUser);
        return true;
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
