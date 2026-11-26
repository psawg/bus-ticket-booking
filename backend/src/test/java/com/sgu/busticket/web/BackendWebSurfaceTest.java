package com.sgu.busticket.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

// Backend chỉ còn API GraphQL + OAuth + cổng VNPay giả lập; giao diện nằm ở dự án frontend
class BackendWebSurfaceTest extends GraphQlTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rootNoLongerServesHtmlPages() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isNotFound());
    }

    @Test
    void legacyMvcPagesAreGone() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isNotFound());
    }

    @Test
    void vnpaySimulatorHomeLinkPointsToFrontend() throws Exception {
        mockMvc.perform(get("/vnpay-sim/checkout").param("vnp_TxnRef", "X").param("vnp_SecureHash", "bad"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"http://localhost:5173/index.html\"")));
    }
}
