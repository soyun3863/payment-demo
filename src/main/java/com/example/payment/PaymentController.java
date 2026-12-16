package com.example.payment;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API: POST /api/payments/validate
 * 요청 예) {"amount": 10000}  →  응답 예) {"valid":true,"amount":10000,"fee":330,"total":10330}
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** 요청 본문 DTO */
    public static class PaymentRequest {
        private BigDecimal amount;

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }
    }

    @PostMapping("/validate")
    public Map<String, Object> validate(@RequestBody PaymentRequest request) {
        BigDecimal fee = paymentService.calculateFee(request.getAmount());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("amount", request.getAmount());
        result.put("fee", fee);
        result.put("total", request.getAmount().add(fee));
        return result;
    }

    /** 검증 실패(IllegalArgumentException)는 400 으로 응답한다. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(IllegalArgumentException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("valid", false);
        body.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }
}
