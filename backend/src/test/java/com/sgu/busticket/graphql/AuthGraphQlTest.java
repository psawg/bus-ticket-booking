package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuthGraphQlTest extends GraphQlTestSupport {

    private static final String LOGIN = """
            mutation($u: String!, $p: String!) { login(username: $u, password: $p) { token user { username role } } }
            """;
    private static final String REGISTER = """
            mutation($in: RegisterInput!) { register(input: $in) { token user { username role } } }
            """;
    private static final String ME = "query { me { username role fullName } }";

    @Autowired
    private UserRepository userRepository;

    @Test
    void login_validCredentials_returnsTokenAndUser() {
        graphQlTester.document(LOGIN).variable("u", "admin").variable("p", "123456").execute()
                .path("login.token").entity(String.class).satisfies(t -> assertThat(t).isNotBlank())
                .path("login.user.role").entity(String.class).isEqualTo("ADMIN");
    }

    @Test
    void login_wrongPassword_returnsBusinessError() {
        graphQlTester.document(LOGIN).variable("u", "admin").variable("p", "sai-mat-khau").execute()
                .errors().expect(e -> "Tên đăng nhập hoặc mật khẩu không chính xác!".equals(e.getMessage())
                        && e.getErrorType() == ErrorType.BAD_REQUEST);
    }

    @Test
    void register_newUser_returnsCustomerToken() {
        String username = "user_" + UUID.randomUUID().toString().substring(0, 8);
        java.util.Map<String, Object> input = java.util.Map.of(
                "username", username, "password", "abcdef", "fullName", "Khách Mới",
                "phone", "0909000111", "email", username + "@mail.com");

        graphQlTester.document(REGISTER).variable("in", input).execute()
                .path("register.user.role").entity(String.class).isEqualTo("CUSTOMER")
                .path("register.token").entity(String.class).satisfies(t -> assertThat(t).isNotBlank());

        graphQlTester.document(REGISTER).variable("in", input).execute()
                .errors().expect(e -> "Tên đăng nhập đã tồn tại, vui lòng chọn tên khác!".equals(e.getMessage()));

        java.util.Map<String, Object> shortPassword = new java.util.HashMap<>(input);
        shortPassword.put("username", username + "x");
        shortPassword.put("password", "123");
        graphQlTester.document(REGISTER).variable("in", shortPassword).execute()
                .errors().expect(e -> "Mật khẩu phải có tối thiểu 6 ký tự!".equals(e.getMessage()));
    }

    @Test
    void me_withToken_returnsUser() {
        graphQl(tokenFor("nhanvien")).document(ME).execute()
                .path("me.username").entity(String.class).isEqualTo("nhanvien")
                .path("me.role").entity(String.class).isEqualTo("EMPLOYEE");
    }

    @Test
    void me_withoutToken_returnsNull() {
        graphQlTester.document(ME).execute().path("me").valueIsNull();
    }

    @Test
    void expiredOrTamperedToken_isTreatedAsAnonymous() {
        String token = tokenFor("admin");
        char last = token.charAt(token.length() - 2);
        String tampered = token.substring(0, token.length() - 2) + (last == 'A' ? 'B' : 'A') + token.charAt(token.length() - 1);
        graphQl(tampered).document(ME).execute().path("me").valueIsNull();
    }

    @Test
    void lockedUser_tokenRejected() {
        String token = tokenFor("khachhang");
        User user = userRepository.findByUsername("khachhang").orElseThrow();
        user.setStatus("LOCKED");
        userRepository.save(user);
        try {
            graphQl(token).document(ME).execute().path("me").valueIsNull();
            graphQlTester.document(LOGIN).variable("u", "khachhang").variable("p", "123456").execute()
                    .errors().expect(e -> "Tài khoản này đã bị khóa bởi Quản trị viên. Vui lòng liên hệ bộ phận hỗ trợ!"
                            .equals(e.getMessage()));
        } finally {
            user.setStatus("ACTIVE");
            userRepository.save(user);
        }
    }
}
