package com.example.payment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** REST API 테스트: 정상은 200 + 수수료, 검증 실패는 400 */
@WebMvcTest(PaymentController.class)
@Import(PaymentService.class)
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("정상 금액이면 200과 수수료를 반환한다")
    void validate_ok() throws Exception {
        mockMvc.perform(post("/api/payments/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 10000}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.valid").value(true))
            .andExpect(jsonPath("$.fee").value(330))
            .andExpect(jsonPath("$.total").value(10330));
    }

    @Test
    @DisplayName("0원이면 400을 반환한다")
    void validate_zero() throws Exception {
        mockMvc.perform(post("/api/payments/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 0}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.valid").value(false));
    }
}
