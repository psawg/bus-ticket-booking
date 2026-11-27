package com.sgu.busticket.controller;

import com.sgu.busticket.service.VnPayCallbackService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Endpoint IPN (Instant Payment Notification) chuẩn VNPay 2.1.0.
 * Cổng VNPay gọi server-to-server tới GET /api/vnpay/ipn để chốt đơn ngay cả khi người dùng tắt trình duyệt.
 */
@RestController
@RequestMapping("/api/vnpay")
public class VnPayIpnController {

    private final VnPayCallbackService vnPayCallbackService;

    public VnPayIpnController(VnPayCallbackService vnPayCallbackService) {
        this.vnPayCallbackService = vnPayCallbackService;
    }

    @GetMapping("/ipn")
    public Map<String, String> handleIpn(HttpServletRequest request,
                                         @RequestParam Map<String, String> fallbackParams) {
        String rawQuery = request.getQueryString();
        Map<String, String> params = (rawQuery != null && !rawQuery.isBlank())
                ? parseQuery(rawQuery)
                : fallbackParams;

        VnPayCallbackService.CallbackResult result = vnPayCallbackService.handleCallback(params);
        return Map.of(
                "RspCode", result.ipnRspCode(),
                "Message", result.ipnMessage()
        );
    }

    private Map<String, String> parseQuery(String queryString) {
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : queryString.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            params.put(key, value);
        }
        return params;
    }
}
