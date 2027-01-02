package com.main2.delivery.store.service.autoorder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.client.AutoOrderClient;
import com.main2.delivery.store.client.AutoOrderClient.IngredientIn;
import com.main2.delivery.store.client.AutoOrderClient.PlanRequest;
import com.main2.delivery.store.client.AutoOrderClient.PlanResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.IngredientStatus;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.PlanItem;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.PlanResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.StatusResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderPlanItemRow;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 자동 발주 (DUDU-42)
//  언제: 재료가 안전재고 밑이 된 순간에만 신호가 옴 (AutoOrderCheckEvent: 주문 차감·실사로 떨어짐, 안전재고 올림, 확정 발주서 취소)
//        + 점주의 "지금 확인" + 하루 한 번 훑기 (ml-python 실패로 못 만든 초안 다시 시도)
//  흐름: ① 확인 (읽기만, 잠금 없음): 그 재료가 (재고 + 오고 있는 양) < 안전재고 인지
//        ② 계산 (트랜잭션 밖): 그 재료의 기본 거래처마다, 그 거래처에서 받는 자동 발주 재료 전부를 ml-python 으로 예측·발주량
//        ③ 저장 (거래처마다 짧은 트랜잭션, AutoOrderWriter): 초안 만들기·고치기. 잠금은 여기서만
//  ml-python 을 기다리는 동안 DB 잠금·커넥션을 쥐지 않음. 확정은 항상 점주
@Slf4j
@Service
@RequiredArgsConstructor
public class AutoOrderService {
    private final AutoOrderRepository autoOrderRepository;
    private final AutoOrderClient autoOrderClient;
    private final AutoOrderWriter autoOrderWriter;

    // ── 설정·점검 ──
    public StatusResponse getStatus(){
        List<IngredientStatus> rows = autoOrderRepository.findCandidates().stream().map(AutoOrderService::status).toList();
        int ready = (int) rows.stream().filter(r -> r.autoOrder() && r.problems().isEmpty()).count();
        int problems = (int) rows.stream().filter(r -> r.autoOrder() && !r.problems().isEmpty()).count();
        return new StatusResponse(autoOrderRepository.isEnabled(), ready, problems, rows);
    }

    @Transactional
    public StatusResponse setEnabled(boolean enabled){
        autoOrderRepository.setEnabled(enabled);
        return getStatus();
    }

    @Transactional
    public StatusResponse setIngredient(Long ingredientId, Boolean enabled){
        if (autoOrderRepository.setIngredientAutoOrder(ingredientId, enabled) == 0){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
        }
        return getStatus();
    }

    @Transactional
    public StatusResponse setLeadTime(Long supplierId, Integer leadTimeDays){
        if (autoOrderRepository.setSupplierLeadTime(supplierId, leadTimeDays) == 0){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        return getStatus();
    }

    // ── 확인·계산 ──
    // [목적] 트리거: 신호로 받은 재료만 확인. 꺼져 있으면 아무것도 안 함
    public void checkIngredients(Collection<Long> ingredientIds){
        if (!autoOrderRepository.isEnabled()){
            return;
        }
        Set<Long> ids = new HashSet<>(ingredientIds);
        List<AutoOrderCandidate> all = autoOrderRepository.findCandidates();
        process(all, all.stream().filter(c -> ids.contains(c.ingredientId()) && c.ready() && c.belowSafety()).toList());
    }

    // [목적] 점주의 "지금 확인": 안전재고 밑인 자동 발주 재료 전부. 꺼져 있으면 400
    public RunResponse run(){
        if (!autoOrderRepository.isEnabled()){
            throw new BusinessException(StoreErrorCode.AUTO_ORDER_DISABLED);
        }
        List<AutoOrderCandidate> all = autoOrderRepository.findCandidates();
        return new RunResponse(true, process(all, all.stream().filter(c -> c.ready() && c.belowSafety()).toList()));
    }

    // [목적] 하루 한 번 훑기: 안전재고 밑인데 열린 자동 초안에 아직 없는 재료 (ml-python 실패 등으로 놓친 것)
    public List<RunResult> sweep(){
        if (!autoOrderRepository.isEnabled()){
            return List.of();
        }
        Set<Long> inDraft = autoOrderRepository.findOpenDraftIngredientIds();
        List<AutoOrderCandidate> all = autoOrderRepository.findCandidates();
        return process(all, all.stream().filter(c -> c.ready() && c.belowSafety() && !inDraft.contains(c.ingredientId())).toList());
    }

    // 확인된 재료를 기본 거래처별로 묶어서 계산 → 저장
    private List<RunResult> process(List<AutoOrderCandidate> all, List<AutoOrderCandidate> triggered){
        if (triggered.isEmpty()){
            return List.of();
        }
        Map<Long, List<AutoOrderCandidate>> bySupplier = triggered.stream()
                .collect(Collectors.groupingBy(AutoOrderCandidate::supplierId, LinkedHashMap::new, Collectors.toList()));
        LocalDate today = LocalDate.now();
        List<RunResult> results = new ArrayList<>();
        for (Map.Entry<Long, List<AutoOrderCandidate>> e : bySupplier.entrySet()){
            results.add(planSupplier(e.getKey(), e.getValue(), all, today));
        }
        return results;
    }

    private RunResult planSupplier(Long supplierId, List<AutoOrderCandidate> triggered, List<AutoOrderCandidate> all, LocalDate today){
        AutoOrderCandidate first = triggered.get(0);
        List<String> names = triggered.stream().map(AutoOrderCandidate::name).toList();
        // 이 거래처에서 받는 자동 발주 재료 = 계산 대상, 가게의 자동 발주 재료 전부 = 학습 데이터 (가게 하나에 모델 하나)
        List<AutoOrderCandidate> training = all.stream().filter(AutoOrderCandidate::autoOrderOn).toList();
        PlanResult result;
        try{
            result = autoOrderClient.plan(buildRequest(training, supplierId, today));
        } catch (RestClientException ex){
            log.warn("자동 발주 계산 실패 storeId={} supplierId={} : {}", TenantContext.get().storeId(), supplierId, ex.getMessage());
            return new RunResult(supplierId, first.supplierName(), "FAILED", null, names, 0, null, "예측 서버에 연결하지 못했어요");
        }
        Map<Long, AutoOrderCandidate> byId = all.stream().collect(Collectors.toMap(AutoOrderCandidate::ingredientId, c -> c));
        try{
            return autoOrderWriter.save(new AutoOrderWriter.SupplierPlan(supplierId, first.supplierName(), first.leadTimeDays(),
                    triggered, byId, result), today);
        } catch (RuntimeException ex){
            // 저장 실패(잠금 대기 초과 등)는 이 거래처만. 다른 거래처는 따로 저장됨. 다음 신호나 하루 한 번 훑기 때 다시
            log.warn("자동 발주 초안 저장 실패 storeId={} supplierId={} : {}", TenantContext.get().storeId(), supplierId, ex.getMessage());
            return new RunResult(supplierId, first.supplierName(), "FAILED", null, names, 0, result.modelAction(), "초안을 저장하지 못했어요");
        }
    }

    private PlanRequest buildRequest(List<AutoOrderCandidate> training, Long supplierId, LocalDate today){
        LocalDate from = today.minusDays(AutoOrderRules.HISTORY_DAYS);
        Map<Long, Map<LocalDate, Long>> usage = autoOrderRepository.findDailyUsage(from, today);
        List<IngredientIn> ingredients = new ArrayList<>();
        for (AutoOrderCandidate c : training){
            boolean target = c.ready() && supplierId.equals(c.supplierId());
            LocalDate start = AutoOrderRules.usageStart(c.createdOn(), today);
            int horizon = target
                    ? AutoOrderRules.horizonDays(autoOrderRepository.findInboundDates(c.ingredientId(), 7), c.createdOn(), today)
                    : 7;
            ingredients.add(new IngredientIn(c.ingredientId(), AutoOrderRules.usageSeries(usage.get(c.ingredientId()), start, today),
                    start, c.stock(), c.incoming(), c.safetyStock(), c.packQty() == null ? 1 : c.packQty(), horizon, target));
        }
        // 휴무(store_closure)는 owner-server 에 있어 아직 보내지 않음 (내부 API 필요)
        return new PlanRequest(TenantContext.get().storeId(), today, List.of(), ingredients);
    }

    // ── 화면용 ──
    // [목적] 자동 발주 초안의 근거 (재료별 예측·N·재고·발주량)
    public PlanResponse getPlan(Long purchaseOrderId){
        var plan = autoOrderRepository.findLatestPlan(purchaseOrderId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.AUTO_ORDER_PLAN_NOT_FOUND));
        List<PlanItem> items = autoOrderRepository.findPlanItems(plan.planId()).stream()
                .map(r -> new PlanItem(r.ingredientId(), r.name(), r.unit(), r.method(), r.historyDays(), r.horizonDays(),
                        r.forecastTotal(), splitDaily(r.daily()), r.stock(), r.incoming(), r.safetyStock(), r.orderQty(), r.packCount()))
                .toList();
        return new PlanResponse(plan.purchaseOrderId(), plan.modelAction(), plan.createdAt(), plan.triggerIngredientId(),
                plan.createdAt().toLocalDate(), items);
    }

    public List<Long> getAutoPurchaseOrderIds(){
        return autoOrderRepository.findAutoPurchaseOrderIds();
    }

    private static IngredientStatus status(AutoOrderCandidate c){
        List<String> problems = new ArrayList<>();
        if (c.autoOrderOn()){
            if (c.safetyStock() <= 0){
                problems.add("SAFETY_STOCK_ZERO");
            }
            if (c.supplierId() == null || c.packQty() == null){
                problems.add("NO_DEFAULT_SUPPLIER");
            }
        }
        return new IngredientStatus(c.ingredientId(), c.name(), c.unit(), c.autoOrderOn(), c.autoOrder(), c.inRecipe(),
                c.stock(), c.incoming(), c.safetyStock(), c.belowSafety(), c.supplierId(), c.supplierName(), c.leadTimeDays(),
                problems);
    }

    private static List<Long> splitDaily(String daily){
        if (daily == null || daily.isBlank()){
            return List.of();
        }
        return Arrays.stream(daily.split(",")).map(Long::parseLong).toList();
    }
}
