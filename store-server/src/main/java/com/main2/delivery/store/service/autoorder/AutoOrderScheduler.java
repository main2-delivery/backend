package com.main2.delivery.store.service.autoorder;

import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.repository.TenantRow;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 하루 한 번 자동 발주 훑기 (DUDU-42)
//  트리거는 "안전재고 밑으로 떨어진 순간" 한 번뿐이라, 그때 ml-python 이 꺼져 있었으면 다시 잡을 기회가 없음
//  → 매일 가게마다 "안전재고 밑인데 열린 자동 초안에 없는 재료"를 모아 다시 계산 (자동 발주를 켠 가게만)
//  가게 하나가 실패해도 다음 가게는 계속
@Slf4j
@Component
@RequiredArgsConstructor
public class AutoOrderScheduler {
    private final TenantRepository tenantRepository;
    private final AutoOrderService autoOrderService;

    @Scheduled(cron = "${store.auto-order.sweep-cron:0 0 6 * * *}", zone = "Asia/Seoul")
    public void sweep(){
        for (TenantRow t : tenantRepository.findAllActive()){
            try{
                List<RunResult> results = TenantContext.call(new CurrentTenant(t.storeId(), t.schemaName()), autoOrderService::sweep);
                if (!results.isEmpty()){
                    log.info("자동 발주 훑기 storeId={} 거래처 {}곳", t.storeId(), results.size());
                }
            } catch (RuntimeException e){
                log.warn("자동 발주 훑기 실패 storeId={} : {}", t.storeId(), e.getMessage());
            }
        }
    }
}
