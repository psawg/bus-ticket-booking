package com.sgu.busticket.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class VnPayService {

    @Value("${vnpay.mode:SIMULATOR}")
    private String mode;

    @Value("${vnpay.tmn-code:SGUBUS01}")
    private String tmnCode;

    @Value("${vnpay.hash-secret:SGU_BUS_TICKET_HMAC_SHA512_SECRET_KEY_2026_DEMO}")
    private String hashSecret;

    @Value("${vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}")
    private String sandboxPayUrl;

    @Value("${vnpay.return-url:http://localhost:5173/payment-result.html}")
    private String returnUrl;

    // Cổng giả lập do backend phục vụ, còn trang gọi tới nằm ở frontend nên phải là URL tuyệt đối
    @Value("${app.backend-url:http://localhost:8080}")
    private String backendUrl;

    private static final DateTimeFormatter VNP_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    // Tạo URL chuyển hướng sang cổng thanh toán kèm chữ ký HMAC-SHA512
    public String buildPaymentUrl(String paymentRef, long amountVnd, String orderInfo, String ipAddress) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, String> vnpParams = new TreeMap<>();
        vnpParams.put("vnp_Version", "2.1.0");
        vnpParams.put("vnp_Command", "pay");
        vnpParams.put("vnp_TmnCode", tmnCode);
        vnpParams.put("vnp_Amount", String.valueOf(amountVnd * 100)); // Quy chuẩn VNPay nhân 100
        vnpParams.put("vnp_CurrCode", "VND");
        vnpParams.put("vnp_TxnRef", paymentRef);
        vnpParams.put("vnp_OrderInfo", orderInfo);
        vnpParams.put("vnp_OrderType", "other");
        vnpParams.put("vnp_Locale", "vn");
        vnpParams.put("vnp_ReturnUrl", returnUrl);
        vnpParams.put("vnp_IpAddr", (ipAddress == null || ipAddress.isBlank()) ? "127.0.0.1" : ipAddress);
        vnpParams.put("vnp_CreateDate", now.format(VNP_TIME_FMT));
        vnpParams.put("vnp_ExpireDate", now.plusMinutes(10).format(VNP_TIME_FMT));

        String queryWithHash = buildSignedQuery(vnpParams);
        String baseUrl = "SANDBOX".equalsIgnoreCase(mode) ? sandboxPayUrl : backendUrl + "/vnpay-sim/checkout";
        return baseUrl + "?" + queryWithHash;
    }

    // Tạo URL callback đã ký số từ cổng mô phỏng trả về hệ thống
    public String buildSignedReturnUrl(String paymentRef, String vnpAmount, String orderInfo,
                                       String responseCode, String bankCode) {
        Map<String, String> returnParams = new TreeMap<>();
        returnParams.put("vnp_TmnCode", tmnCode);
        returnParams.put("vnp_Amount", vnpAmount);
        returnParams.put("vnp_BankCode", (bankCode != null && !bankCode.isBlank()) ? bankCode : "NCB");
        returnParams.put("vnp_OrderInfo", orderInfo);
        returnParams.put("vnp_PayDate", LocalDateTime.now().format(VNP_TIME_FMT));
        returnParams.put("vnp_ResponseCode", responseCode);
        returnParams.put("vnp_TransactionStatus", "00".equals(responseCode) ? "00" : "02");
        returnParams.put("vnp_TransactionNo", String.valueOf(System.currentTimeMillis() % 100000000L));
        returnParams.put("vnp_TxnRef", paymentRef);

        return returnUrl + "?" + buildSignedQuery(returnParams);
    }

    // Xác minh chữ ký HMAC-SHA512 để chặn sửa tham số trên thanh địa chỉ URL
    public boolean verifySignature(Map<String, String> params) {
        String receivedHash = params.get("vnp_SecureHash");
        if (receivedHash == null || receivedHash.isBlank()) {
            return false;
        }

        Map<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!"vnp_SecureHash".equals(key) && !"vnp_SecureHashType".equals(key)
                    && value != null && !value.isEmpty()) {
                sorted.put(key, value);
            }
        }

        String hashData = buildHashData(sorted);
        String expectedHash = hmacSHA512(hashSecret, hashData);
        return expectedHash.equalsIgnoreCase(receivedHash);
    }

    private String buildSignedQuery(Map<String, String> sortedParams) {
        String hashData = buildHashData(sortedParams);
        String secureHash = hmacSHA512(hashSecret, hashData);
        return hashData + "&vnp_SecureHash=" + secureHash;
    }

    private String buildHashData(Map<String, String> sortedParams) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                if (!sb.isEmpty()) {
                    sb.append('&');
                }
                sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
                sb.append('=');
                sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            }
        }
        return sb.toString();
    }

    public String hmacSHA512(String key, String data) {
        try {
            Mac hmac512 = Mac.getInstance("HmacSHA512");
            SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            hmac512.init(secretKey);
            byte[] bytes = hmac512.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hash = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hash.append(String.format("%02x", b & 0xff));
            }
            return hash.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Lỗi tạo chữ ký HMAC-SHA512", ex);
        }
    }
}