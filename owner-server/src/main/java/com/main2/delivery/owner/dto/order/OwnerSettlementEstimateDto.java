package com.main2.delivery.owner.dto.order;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 오늘 요약의 예상 입금액 내역 (dudu-87) , 실제 정산 기록은 dudu-43
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerSettlementEstimateDto {
        private long commissionFee;     // 중개수수료
        private long paymentFee;          // 결제수수료
        private long vat;                         // 두 수수료에 붙는 부가세
        private long ownerDiscount;      // 점주 부담 할인 (쿠폰 생기기 전까지는 0)
        private long expectedPayout;      // 예상 입금액
}
