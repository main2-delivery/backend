package com.main2.delivery.store.service.autoorder;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

// [목적] 자동 발주 숫자 규칙 (DUDU-42). DB·통신 없이 계산만 → 단위 테스트
public final class AutoOrderRules {
    static final int HISTORY_DAYS = 730;     // ml-python 에 보내는 기록 최대 2년 (실험 범위, ml-python 도 800일로 막음)
    static final int MIN_HORIZON = 3;
    static final int MAX_HORIZON = 30;
    static final int INBOUNDS_FOR_MEDIAN = 3; // 입고가 3번 쌓이면 입고 간격의 중앙값으로

    private AutoOrderRules() {
    }

    // [목적] N(며칠치를 시킬지)
    //   입고 3번 이상: 입고 사이 간격(일)의 중앙값 = 점주가 평소 시키던 주기
    //   그 전: 마지막 입고(없으면 재료 등록)부터 오늘까지 = 안전재고에 닿기까지 걸린 기간
    //   3~30일로 자름 (너무 잦거나 너무 많이 쌓이지 않게)
    public static int horizonDays(List<LocalDate> inboundDatesNewestFirst, LocalDate createdOn, LocalDate today){
        int days;
        if (inboundDatesNewestFirst.size() >= INBOUNDS_FOR_MEDIAN){
            List<LocalDate> asc = new ArrayList<>(inboundDatesNewestFirst);
            Collections.sort(asc);
            List<Long> gaps = new ArrayList<>();
            for (int i = 1; i < asc.size(); i++){
                gaps.add(ChronoUnit.DAYS.between(asc.get(i - 1), asc.get(i)));
            }
            Collections.sort(gaps);
            int m = gaps.size();
            days = (int) Math.round(m % 2 == 1 ? gaps.get(m / 2) : (gaps.get(m / 2 - 1) + gaps.get(m / 2)) / 2.0);
        } else {
            LocalDate from = inboundDatesNewestFirst.isEmpty() ? createdOn : inboundDatesNewestFirst.get(0);
            days = (int) ChronoUnit.DAYS.between(from, today);
        }
        return Math.max(MIN_HORIZON, Math.min(MAX_HORIZON, days));
    }

    // [목적] ml-python 에 보낼 사용량 시작일: 재료 등록일과 2년 전 중 늦은 날
    public static LocalDate usageStart(LocalDate createdOn, LocalDate today){
        LocalDate limit = today.minusDays(HISTORY_DAYS);
        return createdOn.isAfter(limit) ? createdOn : limit;
    }

    // [목적] start 부터 어제까지 하루 한 칸. 기록이 없는 날은 0 (주문이 없던 날)
    public static List<Double> usageSeries(Map<LocalDate, Long> byDate, LocalDate start, LocalDate today){
        List<Double> out = new ArrayList<>();
        for (LocalDate d = start; d.isBefore(today); d = d.plusDays(1)){
            Long v = byDate == null ? null : byDate.get(d);
            out.add(v == null ? 0.0 : Math.max(0, v));
        }
        return out;
    }
}
