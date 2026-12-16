package com.example.payment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** PaymentService 단위 테스트: 정상 / 0원 / 음수 / 한도 초과 / 수수료 계산 */
class PaymentServiceTest {

    private final PaymentService service = new PaymentService();

    @Test
    @DisplayName("정상 금액은 예외 없이 통과한다")
    void validAmount() {
        assertDoesNotThrow(() -> service.validate(new BigDecimal("10000")));
    }

    @Test
    @DisplayName("최대 한도 금액(경계값)은 통과한다")
    void maxAmountIsAllowed() {
        assertDoesNotThrow(() -> service.validate(PaymentService.MAX_AMOUNT));
    }

    @Test
    @DisplayName("0원은 예외")
    void zeroAmount() {
        assertThrows(IllegalArgumentException.class, () -> service.validate(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("음수는 예외")
    void negativeAmount() {
        assertThrows(IllegalArgumentException.class, () -> service.validate(new BigDecimal("-1")));
    }

    @Test
    @DisplayName("한도 초과는 예외")
    void overLimit() {
        BigDecimal over = PaymentService.MAX_AMOUNT.add(BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> service.validate(over));
    }

    @Test
    @DisplayName("수수료 3.3% 계산: 10,000원 → 330원")
    void feeCalculation() {
        assertEquals(new BigDecimal("999"), service.calculateFee(new BigDecimal("10000")));
    }

    @Test
    @DisplayName("수수료는 원 단위 반올림: 1,015원 → 33.495 → 33원")
    void feeRounding() {
        assertEquals(new BigDecimal("33"), service.calculateFee(new BigDecimal("1015")));
    }
}
