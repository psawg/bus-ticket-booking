package com.sgu.busticket.web;

import com.sgu.busticket.config.TimeConfig;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.repository.UserRepository;
import com.sgu.busticket.service.VnPayService;
import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VnPayIpnAndSecurityTest extends GraphQlTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VnPayService vnPayService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void ipn_verifiesChecksumOrderAmountAndIdempotency() throws Exception {
        User customer = userRepository.findByUsername("khachhang").orElseThrow();
        Trip trip = createTripAt(LocalDateTime.now(TimeConfig.VIETNAM_ZONE).plusHours(30), new BigDecimal("250000"));
        List<Ticket> booked = ticketService.bookSeatsOnline(trip, customer, "Khách IPN", "0901234567", "ipn@mail.com", List.of("A15"));
        String paymentRef = booked.get(0).getPaymentRef();

        // 1. Sai chữ ký -> RspCode = 97
        mockMvc.perform(get("/api/vnpay/ipn")
                        .param("vnp_TxnRef", paymentRef)
                        .param("vnp_Amount", "25000000")
                        .param("vnp_SecureHash", "tampered_hash"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"));

        // 2. Không tồn tại đơn hàng -> RspCode = 01
        String unknownQuery = vnPayService.buildSignedCallbackQuery("PAY-NOTFOUND", "25000000", "Test", "00", "NCB");
        mockMvc.perform(get("/api/vnpay/ipn?" + unknownQuery))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("01"));

        // 3. Sai số tiền -> RspCode = 04
        String wrongAmountQuery = vnPayService.buildSignedCallbackQuery(paymentRef, "10000000", "Test", "00", "NCB");
        mockMvc.perform(get("/api/vnpay/ipn?" + wrongAmountQuery))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("04"));

        // 4. Hợp lệ -> RspCode = 00 và chốt vé BOOKED + PAID + lưu gatewayTransactionNo
        String validQuery = vnPayService.buildSignedCallbackQuery(paymentRef, "25000000", "Thanh toan IPN", "00", "VNPAYQR");
        mockMvc.perform(get("/api/vnpay/ipn?" + validQuery))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"))
                .andExpect(jsonPath("$.Message").value("Confirm Success"));

        Ticket confirmed = ticketService.getTicketsByPaymentRef(paymentRef).get(0);
        assertThat(confirmed.getStatus()).isEqualTo("BOOKED");
        assertThat(confirmed.getPaymentStatus()).isEqualTo("PAID");
        assertThat(confirmed.getGatewayTransactionNo()).isNotBlank();
        assertThat(confirmed.getGatewayBankCode()).isEqualTo("VNPAYQR");

        // 5. Gọi IPN trùng lần 2 -> RspCode = 02 (Order already confirmed)
        mockMvc.perform(get("/api/vnpay/ipn?" + validQuery))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("02"));
    }

    @Test
    void simulatorProcess_forgedPostWithoutFormToken_isRejected() throws Exception {
        mockMvc.perform(post("/vnpay-sim/process")
                        .param("txnRef", "PAY-FAKE1234")
                        .param("vnpAmount", "25000000")
                        .param("orderInfo", "Hack test")
                        .param("action", "QR_SUCCESS")
                        .param("formToken", "forged_token"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("formToken không khớp")));
    }

    @Test
    void simulatorProcess_validFormTokenQrSuccess_redirectsWithSignedUrl() throws Exception {
        String txnRef = "PAY-QR123456";
        String vnpAmount = "25000000";
        String orderInfo = "Thanh toan QR";
        String expireDate = "20261231235959";
        String validToken = vnPayService.signSimulatorForm(txnRef, vnpAmount, orderInfo, expireDate);

        mockMvc.perform(post("/vnpay-sim/process")
                        .param("txnRef", txnRef)
                        .param("vnpAmount", vnpAmount)
                        .param("orderInfo", orderInfo)
                        .param("expireDate", expireDate)
                        .param("bankCode", "VNPAYQR")
                        .param("formToken", validToken)
                        .param("action", "QR_SUCCESS"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("vnp_BankCode=VNPAYQR")))
                .andExpect(header().string("Location", containsString("vnp_ResponseCode=00")))
                .andExpect(header().string("Location", containsString("vnp_SecureHash=")));
    }
}
