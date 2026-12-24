package com.main2.delivery.owner.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

// 이탈 예측 CSV (DUDU-130): ml-python csv_io.py 와 칸 모양이 같아야 함
class ChurnCsvTest {

    private static Map<String, Object> features(long orders, double days) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orders", orders);
        m.put("days_since_last_order", days);
        return m;
    }

    @Test
    void 학습용은_마지막에_churned_주문했으면_0_안했으면_1() {
        Map<Long, Map<String, Object>> rows = new LinkedHashMap<>();
        rows.put(1L, features(3, 2.5));
        rows.put(2L, features(0, 60.0));

        String csv = ChurnCsv.features(rows, Set.of(1L));

        assertThat(csv).isEqualTo("user_id,orders,days_since_last_order,churned\n1,3,2.5,0\n2,0,60.0,1\n");
    }

    @Test
    void 예측용은_churned_칸이_없음() {
        Map<Long, Map<String, Object>> rows = new LinkedHashMap<>();
        rows.put(7L, features(1, 10.0));

        assertThat(ChurnCsv.features(rows, null)).isEqualTo("user_id,orders,days_since_last_order\n7,1,10.0\n");
    }

    @Test
    void 결과_CSV_읽기_이유는_세로줄로_나눔_빈_이유도_허용() {
        String csv = "user_id,probability,reasons\r\n10,0.8123,payment_fail|orders_recent14\r\n11,0.1000,\r\n\r\n";

        List<ChurnCsv.Prediction> result = ChurnCsv.predictions(csv);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).userId()).isEqualTo(10L);
        assertThat(result.get(0).probability()).isEqualTo(0.8123);
        assertThat(result.get(0).reasons()).containsExactly("payment_fail", "orders_recent14");
        assertThat(result.get(1).reasons()).isEmpty();
    }
}
