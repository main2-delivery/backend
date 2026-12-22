package com.main2.delivery.store.dto.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.main2.delivery.store.repository.LedgerRow;
import com.main2.delivery.store.service.ledger.LedgerType;

// 원장 응답에 출처(주문 번호·입고 번호)가 그대로 실리는지
class LedgerEntryResponseTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 22, 12, 0);

    @Test
    void 주문_차감_줄은_주문_번호를_담는다() {
        LedgerRow row = new LedgerRow(1L, 10L, "등심", "g", LedgerType.DEDUCT, -300, 700, null, null, 1234L, AT);

        LedgerEntryResponse res = LedgerEntryResponse.from(row);

        assertThat(res.orderId()).isEqualTo(1234L);
        assertThat(res.inboundId()).isNull();
        assertThat(res.type()).isEqualTo("DEDUCT");
    }

    @Test
    void 입고_줄은_입고_번호를_담는다() {
        LedgerRow row = new LedgerRow(2L, 10L, "등심", "g", LedgerType.INBOUND, 5000, 5700, null, 55L, null, AT);

        LedgerEntryResponse res = LedgerEntryResponse.from(row);

        assertThat(res.inboundId()).isEqualTo(55L);
        assertThat(res.orderId()).isNull();
    }
}
