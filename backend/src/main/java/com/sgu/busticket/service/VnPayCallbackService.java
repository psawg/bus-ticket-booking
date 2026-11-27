package com.sgu.busticket.service;

import com.sgu.busticket.entity.Ticket;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Xử lý hợp nhất callback chuẩn VNPay 2.1.0 cho cả Return URL (GraphQL vnpayReturn)
 * và IPN Server-to-Server (GET /api/vnpay/ipn).
 */
@Service
public class VnPayCallbackService {

    public record CallbackResult(
            boolean success,
            String ipnRspCode,
            String ipnMessage,
            String userMessage,
            String paymentRef,
            List<String> ticketCodes
    ) {
    }

    private final VnPayService vnPayService;
    private final TicketService ticketService;

    public VnPayCallbackService(VnPayService vnPayService, TicketService ticketService) {
        this.vnPayService = vnPayService;
        this.ticketService = ticketService;
    }

    public CallbackResult handleCallback(Map<String, String> params) {
        String paymentRef = params.get("vnp_TxnRef");

        if (!vnPayService.verifySignature(params)) {
            return new CallbackResult(false, "97", "Invalid Checksum",
                    "Cảnh báo bảo mật: Chữ ký giao dịch (vnp_SecureHash) không hợp lệ! Giao dịch bị từ chối.",
                    paymentRef, null);
        }

        if (!vnPayService.matchesTmnCode(params.get("vnp_TmnCode"))) {
            return new CallbackResult(false, "97", "Invalid Checksum",
                    "Cảnh báo bảo mật: Mã đơn vị thanh toán (vnp_TmnCode) không khớp hệ thống!",
                    paymentRef, null);
        }

        if (paymentRef == null || paymentRef.isBlank()) {
            return new CallbackResult(false, "01", "Order not Found",
                    "Không tìm thấy mã đơn thanh toán!", null, null);
        }

        List<Ticket> allTickets = ticketService.getTicketsByPaymentRef(paymentRef);
        if (allTickets.isEmpty()) {
            return new CallbackResult(false, "01", "Order not Found",
                    "Không tìm thấy đơn thanh toán " + paymentRef + "!", paymentRef, null);
        }

        long returnedVnpAmount;
        try {
            returnedVnpAmount = Long.parseLong(params.getOrDefault("vnp_Amount", ""));
        } catch (NumberFormatException ex) {
            return new CallbackResult(false, "04", "Invalid Amount",
                    "Cảnh báo bảo mật: Định dạng số tiền thanh toán không hợp lệ!", paymentRef, null);
        }

        List<Ticket> pendingTickets = allTickets.stream()
                .filter(t -> "PENDING_PAYMENT".equalsIgnoreCase(t.getStatus()))
                .toList();
        List<Ticket> paidTickets = allTickets.stream()
                .filter(t -> "PAID".equalsIgnoreCase(t.getPaymentStatus())
                        || "BOOKED".equalsIgnoreCase(t.getStatus())
                        || "CHECKED_IN".equalsIgnoreCase(t.getStatus()))
                .toList();

        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        String transactionNo = params.get("vnp_TransactionNo");
        String bankCode = params.get("vnp_BankCode");

        // Idempotency: đơn đã được xác nhận trước đó (ví dụ IPN đến trước Return URL hoặc khách F5 trang kết quả)
        if (pendingTickets.isEmpty() && !paidTickets.isEmpty()) {
            long paidExpectedAmount = sumPrice(paidTickets).longValue() * 100;
            if (paidExpectedAmount != returnedVnpAmount) {
                return new CallbackResult(false, "04", "Invalid Amount",
                        "Cảnh báo bảo mật: Số tiền thanh toán không khớp với đơn hàng!", paymentRef, null);
            }
            List<String> codes = paidTickets.stream().map(Ticket::getTicketCode).toList();
            return new CallbackResult(true, "02", "Order already confirmed",
                    "Đơn hàng đã được xác nhận thanh toán thành công (" + paidTickets.size() + " vé: "
                            + String.join(", ", codes) + ")!",
                    paymentRef, codes);
        }

        if (pendingTickets.isEmpty()) {
            return new CallbackResult(false, "02", "Order already cancelled",
                    "Đơn thanh toán này đã bị hủy hoặc hết thời gian giữ ghế!", paymentRef, null);
        }

        long expectedVnpAmount = sumPrice(pendingTickets).longValue() * 100;
        if (expectedVnpAmount != returnedVnpAmount) {
            return new CallbackResult(false, "04", "Invalid Amount",
                    "Cảnh báo bảo mật: Số tiền thanh toán không khớp với đơn hàng!", paymentRef, null);
        }

        boolean gatewayApproved = "00".equals(responseCode)
                && (transactionStatus == null || transactionStatus.isBlank() || "00".equals(transactionStatus));
        if (!gatewayApproved) {
            String reason = "51".equals(responseCode)
                    ? "Thanh toán thất bại (Mã 51): Tài khoản không đủ số dư. Bạn vẫn còn thời gian giữ ghế để thử lại."
                    : "Giao dịch không thành công hoặc đã bị hủy trên cổng thanh toán (Mã " + responseCode + ").";
            // Theo chuẩn VNPay IPN: vẫn phản hồi RspCode=00 để xác nhận đã ghi nhận kết quả thất bại, tránh VNPay retry vô hạn
            return new CallbackResult(false, "00", "Confirm Success", reason, paymentRef, null);
        }

        try {
            List<Ticket> confirmed = ticketService.confirmOnlinePayment(paymentRef, "VNPAY", transactionNo, bankCode);
            List<String> codes = confirmed.stream().map(Ticket::getTicketCode).toList();
            String txSuffix = (transactionNo != null && !transactionNo.isBlank()) ? " Mã giao dịch VNPay: " + transactionNo : "";
            return new CallbackResult(true, "00", "Confirm Success",
                    "Thanh toán tự động VNPay thành công (" + confirmed.size() + " vé: "
                            + String.join(", ", codes) + ")!" + txSuffix,
                    paymentRef, codes);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return new CallbackResult(false, "02", "Order already confirmed", ex.getMessage(), paymentRef, null);
        }
    }

    private BigDecimal sumPrice(List<Ticket> tickets) {
        return tickets.stream()
                .map(t -> t.getTotalPrice() == null ? BigDecimal.ZERO : t.getTotalPrice())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
