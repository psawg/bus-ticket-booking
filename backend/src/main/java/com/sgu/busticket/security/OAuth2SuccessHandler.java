package com.sgu.busticket.security;

import com.sgu.busticket.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

// Google xác thực xong -> cấp JWT của hệ thống rồi trả về frontend qua fragment (#) để token không lọt vào log server
@Component
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final GoogleUserProvisioner provisioner;
    private final JwtService jwtService;
    private final String frontendUrl;

    public OAuth2SuccessHandler(GoogleUserProvisioner provisioner, JwtService jwtService,
                                @Value("${app.frontend-url}") String frontendUrl) {
        this.provisioner = provisioner;
        this.jwtService = jwtService;
        this.frontendUrl = frontendUrl;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2User googleUser = (OAuth2User) authentication.getPrincipal();
        try {
            User user = provisioner.provision(googleUser.getName(), googleUser.getAttribute("email"), googleUser.getAttribute("name"));
            response.sendRedirect(frontendUrl + "/oauth-callback.html#token=" + jwtService.generateToken(user));
        } catch (SecurityException | IllegalArgumentException ex) {
            response.sendRedirect(loginErrorUrl(frontendUrl, ex.getMessage()));
        }
    }

    public static String loginErrorUrl(String frontendUrl, String message) {
        return frontendUrl + "/login.html#error=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
    }
}
