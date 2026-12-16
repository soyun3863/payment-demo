package com.example.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Service;

/**
 * 결제 금액 검증과 수수료 계산을 담당하는 비즈니스 로직.
 * 테스트(PaymentServiceTest)의 주 대상이다.
 */
@Service
public class PaymentService {

    /** 1회 결제 최대 한도: 10,000,000원 */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("10000000");

    /** 수수료율 3.3% */
    public static final BigDecimal FEE_RATE = new BigDecimal("0.033");

    /**
     * 금액이 0 이하이거나 한도를 넘으면 예외를 던진다.
     */
    public void validate(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("금액은 필수입니다.");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("금액은 0보다 커야 합니다.");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("결제 한도(" + MAX_AMOUNT.toPlainString() + "원)를 초과했습니다.");
        }
    }

    /**
     * 수수료 = 금액 x 3.3%, 원 단위 반올림(HALF_UP). 검증을 먼저 수행한다.
     */
    public BigDecimal calculateFee(BigDecimal amount) {
        validate(amount);
        return amount.multiply(FEE_RATE).setScale(0, RoundingMode.HALF_UP);
    }
}
