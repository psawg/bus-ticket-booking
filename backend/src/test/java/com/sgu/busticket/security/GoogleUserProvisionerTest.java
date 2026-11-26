package com.sgu.busticket.security;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.service.UserService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoogleUserProvisionerTest extends GraphQlTestSupport {

    @Autowired
    private GoogleUserProvisioner provisioner;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    private static String uid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String newEmail() {
        return "gg_" + uid() + "@gmail.com";
    }

    private String newGoogleId() {
        return "sub-" + UUID.randomUUID();
    }

    @Test
    void provision_newEmail_createsCustomer() {
        String email = newEmail();
        User user = provisioner.provision(newGoogleId(), email, "Nguyễn Google");

        assertThat(user.getId()).isNotNull();
        assertThat(user.getRole()).isEqualTo("CUSTOMER");
        assertThat(user.getStatus()).isEqualTo("ACTIVE");
        assertThat(user.getFullName()).isEqualTo("Nguyễn Google");
        assertThat(user.getEmail()).isEqualTo(email);
        assertThat(user.getUsername()).isEqualTo(email);
    }

    @Test
    void provision_sameGoogleAccount_reusesUser_evenAfterProfileEmailChange() {
        String googleId = newGoogleId();
        User first = provisioner.provision(googleId, newEmail(), "Người Dùng A");
        first.setEmail("doi_email_" + uid() + "@example.com");
        userRepository.save(first);

        User second = provisioner.provision(googleId, newEmail(), "Người Dùng A");
        assertThat(second.getId()).isEqualTo(first.getId());
    }

    // Tài khoản thường tự khai username/email (không ai xác minh) không được chiếm đăng nhập Google của chủ email thật
    @Test
    void provision_emailClaimedByLocalAccounts_doesNotLinkToThem() {
        String victimEmail = newEmail();
        User squatByUsername = localUser(victimEmail, null);
        User squatByEmail = localUser("attacker_" + uid(), victimEmail.toUpperCase());

        User googleUser = provisioner.provision(newGoogleId(), victimEmail, "Chủ Email Thật");

        assertThat(googleUser.getId()).isNotIn(squatByUsername.getId(), squatByEmail.getId());
        assertThat(googleUser.getEmail()).isEqualTo(victimEmail);
        assertThat(googleUser.getUsername()).isNotEqualTo(victimEmail).hasSizeLessThanOrEqualTo(50);
        assertThat(userRepository.findByUsername(googleUser.getUsername())).isPresent();
    }

    @Test
    void provision_missingGoogleIdOrEmail_isRejected() {
        assertThatThrownBy(() -> provisioner.provision(null, newEmail(), "X")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> provisioner.provision(newGoogleId(), " ", "X")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void provision_lockedUser_throws() {
        String googleId = newGoogleId();
        User user = provisioner.provision(googleId, newEmail(), "Sẽ Bị Khóa");
        user.setStatus("LOCKED");
        userRepository.save(user);

        assertThatThrownBy(() -> provisioner.provision(googleId, user.getEmail(), "Sẽ Bị Khóa"))
                .isInstanceOf(SecurityException.class)
                .hasMessage("Tài khoản này đã bị khóa bởi Quản trị viên. Vui lòng liên hệ bộ phận hỗ trợ!");
    }

    private User localUser(String username, String email) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(userService.hashPassword("attacker-pass"));
        user.setFullName("Kẻ Chiếm Email");
        user.setEmail(email);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        return userRepository.save(user);
    }
}
