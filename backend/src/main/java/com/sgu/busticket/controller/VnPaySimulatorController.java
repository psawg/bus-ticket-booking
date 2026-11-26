package com.sgu.busticket.controller;

import com.sgu.busticket.service.VnPayService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
@RequestMapping("/vnpay-sim")
public class VnPaySimulatorController {

    private final VnPayService vnPayService;
    private final String frontendUrl;

    public VnPaySimulatorController(VnPayService vnPayService,
                                    @Value("${app.frontend-url}") String frontendUrl) {
        this.vnPayService = vnPayService;
        this.frontendUrl = frontendUrl;
    }

    @ModelAttribute("frontendUrl")
    public String frontendUrl() {
        return frontendUrl;
    }

    @GetMapping("/checkout")
    public String showGateway(@RequestParam Map<String, String> params, Model model) {
        if (!vnPayService.verifySignature(params)) {
            model.addAttribute("signatureError", "Chữ ký yêu cầu thanh toán (vnp_SecureHash) không hợp lệ!");
            return "payment/vnpay-sim";
        }

        long rawAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "0"));
        model.addAttribute("txnRef", params.get("vnp_TxnRef"));
        model.addAttribute("vnpAmount", params.get("vnp_Amount"));
        model.addAttribute("displayAmount", rawAmount / 100);
        model.addAttribute("orderInfo", params.get("vnp_OrderInfo"));
        return "payment/vnpay-sim";
    }

    @PostMapping("/process")
    public String processGatewayPayment(@RequestParam String txnRef,
                                        @RequestParam String vnpAmount,
                                        @RequestParam String orderInfo,
                                        @RequestParam String action,
                                        @RequestParam(required = false) String cardNumber,
                                        @RequestParam(required = false) String cardHolder,
                                        @RequestParam(required = false) String otpCode,
                                        Model model) {
        String responseCode;
        if ("SUCCESS".equalsIgnoreCase(action)) {
            String cleanCard = cardNumber != null ? cardNumber.replaceAll("\\s+", "") : "";
            String cleanOtp = otpCode != null ? otpCode.trim() : "";

            if (!"9704198526191432198".equals(cleanCard) || !"123456".equals(cleanOtp)) {
                model.addAttribute("txnRef", txnRef);
                model.addAttribute("vnpAmount", vnpAmount);
                model.addAttribute("displayAmount", Long.parseLong(vnpAmount) / 100);
                model.addAttribute("orderInfo", orderInfo);
                model.addAttribute("gatewayError", "Số thẻ test (9704198526191432198) hoặc mã OTP (123456) không đúng!");
                return "payment/vnpay-sim";
            }
            responseCode = "00"; // Thành công
        } else if ("INSUFFICIENT_FUNDS".equalsIgnoreCase(action)) {
            responseCode = "51"; // Tài khoản không đủ số dư
        } else {
            responseCode = "24"; // Khách hàng hủy giao dịch
        }

        String signedReturnUrl = vnPayService.buildSignedReturnUrl(txnRef, vnpAmount, orderInfo, responseCode, "NCB");
        return "redirect:" + signedReturnUrl;
    }
}