package com.sgu.busticket.controller;

import com.sgu.busticket.service.VnPayService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Cổng VNPay giả lập — CHỈ được kích hoạt khi vnpay.mode=SIMULATOR (mặc định).
 * Khi chuyển sang vnpay.mode=SANDBOX để chạy VNPay thật, controller này tự động tắt hoàn toàn.
 */
@Controller
@RequestMapping("/vnpay-sim")
@ConditionalOnProperty(name = "vnpay.mode", havingValue = "SIMULATOR", matchIfMissing = true)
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
        if (!vnPayService.verifySignature(params) || !vnPayService.matchesTmnCode(params.get("vnp_TmnCode"))) {
            model.addAttribute("signatureError", "Chữ ký yêu cầu thanh toán (vnp_SecureHash) không hợp lệ!");
            return "payment/vnpay-sim";
        }

        long rawAmount;
        try {
            rawAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "0"));
        } catch (NumberFormatException ex) {
            model.addAttribute("signatureError", "Số tiền thanh toán không hợp lệ!");
            return "payment/vnpay-sim";
        }

        String txnRef = params.get("vnp_TxnRef");
        String vnpAmount = params.get("vnp_Amount");
        String orderInfo = params.get("vnp_OrderInfo");
        String expireDate = params.getOrDefault("vnp_ExpireDate", "");
        String bankCode = params.getOrDefault("vnp_BankCode", "VNBANK");

        populateModel(model, txnRef, vnpAmount, rawAmount / 100, orderInfo, expireDate, bankCode);
        return "payment/vnpay-sim";
    }

    @PostMapping("/process")
    public String processGatewayPayment(@RequestParam String txnRef,
                                        @RequestParam String vnpAmount,
                                        @RequestParam String orderInfo,
                                        @RequestParam(required = false, defaultValue = "") String expireDate,
                                        @RequestParam(required = false, defaultValue = "VNBANK") String bankCode,
                                        @RequestParam(required = false) String formToken,
                                        @RequestParam String action,
                                        @RequestParam(required = false) String cardNumber,
                                        @RequestParam(required = false) String cardHolder,
                                        @RequestParam(required = false) String otpCode,
                                        Model model) {
        // Chống giả mạo POST trực tiếp vào /vnpay-sim/process để lấy chữ ký thành công
        if (!vnPayService.verifySimulatorForm(txnRef, vnpAmount, orderInfo, expireDate, formToken)) {
            model.addAttribute("signatureError", "Phiên giao dịch không hợp lệ hoặc đã bị chỉnh sửa (formToken không khớp)!");
            return "payment/vnpay-sim";
        }

        long rawAmount;
        try {
            rawAmount = Long.parseLong(vnpAmount);
        } catch (NumberFormatException ex) {
            model.addAttribute("signatureError", "Số tiền thanh toán không hợp lệ!");
            return "payment/vnpay-sim";
        }

        String responseCode;
        String resolvedBank = "NCB";
        if ("QR_SUCCESS".equalsIgnoreCase(action)) {
            responseCode = "00";
            resolvedBank = "VNPAYQR";
        } else if ("SUCCESS".equalsIgnoreCase(action)) {
            String cleanCard = cardNumber != null ? cardNumber.replaceAll("\\s+", "") : "";
            String cleanOtp = otpCode != null ? otpCode.trim() : "";

            if (!"9704198526191432198".equals(cleanCard) || !"123456".equals(cleanOtp)) {
                populateModel(model, txnRef, vnpAmount, rawAmount / 100, orderInfo, expireDate, bankCode);
                model.addAttribute("gatewayError", "Số thẻ test (9704198526191432198) hoặc mã OTP (123456) không đúng!");
                return "payment/vnpay-sim";
            }
            responseCode = "00";
        } else if ("INSUFFICIENT_FUNDS".equalsIgnoreCase(action)) {
            responseCode = "51";
        } else {
            responseCode = "24";
        }

        String signedReturnUrl = vnPayService.buildSignedReturnUrl(txnRef, vnpAmount, orderInfo, responseCode, resolvedBank);
        return "redirect:" + signedReturnUrl;
    }

    private void populateModel(Model model, String txnRef, String vnpAmount, long displayAmount,
                               String orderInfo, String expireDate, String bankCode) {
        model.addAttribute("txnRef", txnRef);
        model.addAttribute("vnpAmount", vnpAmount);
        model.addAttribute("displayAmount", displayAmount);
        model.addAttribute("orderInfo", orderInfo);
        model.addAttribute("expireDate", expireDate);
        model.addAttribute("bankCode", bankCode);
        model.addAttribute("formToken", vnPayService.signSimulatorForm(txnRef, vnpAmount, orderInfo, expireDate));
    }
}
