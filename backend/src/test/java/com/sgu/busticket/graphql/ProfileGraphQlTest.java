package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.security.GoogleUserProvisioner;
import com.sgu.busticket.security.JwtService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;

class ProfileGraphQlTest extends GraphQlTestSupport {

    private static final String CHANGE_PASSWORD = """
            mutation($c: String!, $n: String!) { changePassword(currentPassword: $c, newPassword: $n) }
            """;

    private String newUsername() {
        return "prof_" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void changePassword_wrongCurrent_rejected() {
        String username = newUsername();
        String token = registerCustomer(username, "matkhau1");

        graphQl(token).document(CHANGE_PASSWORD).variable("c", "sai-roi").variable("n", "matkhau2").execute()
                .errors().expect(e -> "Mật khẩu hiện tại không chính xác!".equals(e.getMessage()));

        graphQl(token).document(CHANGE_PASSWORD).variable("c", "matkhau1").variable("n", "123").execute()
                .errors().expect(e -> "Mật khẩu mới phải có ít nhất 6 ký tự!".equals(e.getMessage()));

        graphQl(token).document(CHANGE_PASSWORD).variable("c", "matkhau1").variable("n", "matkhau2").execute()
                .path("changePassword").entity(Boolean.class).isEqualTo(true);

        org.assertj.core.api.Assertions.assertThat(tokenFor(username, "matkhau2")).isNotBlank();
    }

    @Autowired
    private GoogleUserProvisioner googleUserProvisioner;

    @Autowired
    private JwtService jwtService;

    // Trang hồ sơ dùng cờ này để ẩn form đổi mật khẩu (tài khoản Google có mật khẩu ngẫu nhiên, không ai biết)
    @Test
    void me_googleAccountFlag() {
        String localToken = registerCustomer(newUsername(), "matkhau1");
        graphQl(localToken).document("query { me { googleAccount } }").execute()
                .path("me.googleAccount").entity(Boolean.class).isEqualTo(false);

        User googleUser = googleUserProvisioner.provision("sub-" + UUID.randomUUID(), "gg_" + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com", "Google User");
        graphQl(jwtService.generateToken(googleUser)).document("query { me { googleAccount } }").execute()
                .path("me.googleAccount").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void updateProfile_changesFullName() {
        String token = registerCustomer(newUsername(), "matkhau1");
        graphQl(token).document("""
                        mutation($in: ProfileInput!) { updateProfile(input: $in) { fullName address } }
                        """)
                .variable("in", Map.of("fullName", "Tên Mới Cập Nhật", "phone", "0911222333",
                        "email", "moi@mail.com", "address", "Quận 5"))
                .execute()
                .path("updateProfile.fullName").entity(String.class).isEqualTo("Tên Mới Cập Nhật")
                .path("updateProfile.address").entity(String.class).isEqualTo("Quận 5");
    }
}
