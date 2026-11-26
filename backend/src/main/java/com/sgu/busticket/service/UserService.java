package com.sgu.busticket.service;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class UserService {

    // Nhận diện hash BCrypt ($2a$/$2b$/$2y$...) để phân biệt với hash SHA-256 cũ
    private static final Pattern BCRYPT_PATTERN = Pattern.compile("^\\$2[aby]\\$\\d{2}\\$.{53}$");

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public String hashPassword(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    // Hash kiểu cũ (SHA-256 không salt) - chỉ dùng để xác thực ngược cho dữ liệu demo/cũ
    private String legacySha256(String rawPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Lỗi mã hóa mật khẩu", e);
        }
    }

    // So khớp mật khẩu thô với hash đã lưu, tương thích cả hash BCrypt mới và hash SHA-256 cũ
    public boolean matchesPassword(String rawPassword, String storedHash) {
        if (storedHash == null || rawPassword == null) {
            return false;
        }
        if (BCRYPT_PATTERN.matcher(storedHash).matches()) {
            return passwordEncoder.matches(rawPassword, storedHash);
        }
        return storedHash.equalsIgnoreCase(legacySha256(rawPassword));
    }

    // Đăng ký tài khoản mới -> Hệ thống tự động gán vai trò CUSTOMER & ACTIVE
    public boolean registerCustomer(User user) {
        if (userRepository.existsByUsername(user.getUsername().trim())) {
            return false;
        }
        user.setUsername(user.getUsername().trim());
        user.setPassword(hashPassword(user.getPassword()));
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        userRepository.save(user);
        return true;
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username).orElse(null);
    }

    // Kiểm tra đăng nhập (trả về User nếu đúng mật khẩu, kể cả khi bị khóa để Controller báo rõ lý do)
    public User authenticate(String username, String rawPassword) {
        Optional<User> userOpt = userRepository.findByUsername(username);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (matchesPassword(rawPassword, user.getPassword())) {
                // Mật khẩu còn ở dạng SHA-256 cũ -> tự nâng cấp lên BCrypt ngay khi đăng nhập thành công
                if (!BCRYPT_PATTERN.matcher(user.getPassword()).matches()) {
                    user.setPassword(hashPassword(rawPassword));
                    userRepository.save(user);
                }
                return user;
            }
        }
        return null;
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public User getUserById(Long id) {
        return userRepository.findById(id).orElse(null);
    }

    public void saveUser(User user) {
        userRepository.save(user);
    }

    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }
}
