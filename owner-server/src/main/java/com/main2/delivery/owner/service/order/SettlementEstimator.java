package com.main2.delivery.owner.service.order;

import com.main2.delivery.owner.dto.order.OwnerSettlementEstimateDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 매출로 예상 입금액을 계산 (DUDU-87). DB 를 안 쓰고 계산만 함
// 예상 입금액 = 매출 − 중개수수료 − 결제수수료 − 부가세 − 점주 부담 할인
@Component
public class SettlementEstimator {

    private final double commissionRate;
    private final double paymentFeeRate;
    private final double vatRate;

    public SettlementEstimator(@Value("${ddip.settlement.commission-rate}") double commissionRate,
                               @Value("${ddip.settlement.payment-fee-rate}") double paymentFeeRate,
                               @Value("${ddip.settlement.vat-rate}") double vatRate) {
        this.commissionRate = commissionRate;
        this.paymentFeeRate = paymentFeeRate;
        this.vatRate = vatRate;
    }

    // 하루 합계로 한 번만 계산 (주문마다 반올림하면 합이 어긋남)
    public OwnerSettlementEstimateDto estimate(long salesAmount, long ownerDiscount) {
        long commissionFee = Math.round((salesAmount - ownerDiscount) * commissionRate);
        long paymentFee = Math.round(salesAmount * paymentFeeRate);
        long vat = Math.round((commissionFee + paymentFee) * vatRate);
        long expectedPayout = salesAmount - commissionFee - paymentFee - vat - ownerDiscount;
        return OwnerSettlementEstimateDto.builder()
                .commissionFee(commissionFee)
                .paymentFee(paymentFee)
                .vat(vat)
                .ownerDiscount(ownerDiscount)
                .expectedPayout(expectedPayout)
                .build();
    }
    // 정산 내역에 "그때 적용한 요율"을 같이 저장하려고 꺼내 줌 (DUDU-114)
    public double getCommissionRate() { return commissionRate; }
    public double getPaymentFeeRate() { return paymentFeeRate; }
    public double getVatRate() { return vatRate; }
}