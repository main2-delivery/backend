package com.main2.delivery.store.service.autoorder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.client.AutoOrderClient;
import com.main2.delivery.store.client.AutoOrderClient.IngredientIn;
import com.main2.delivery.store.client.AutoOrderClient.IngredientPlan;
import com.main2.delivery.store.client.AutoOrderClient.PlanRequest;
import com.main2.delivery.store.client.AutoOrderClient.PlanResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.IngredientStatus;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.PlanItem;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.PlanResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.StatusResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderItemRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderPlanItemRow;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.repository.AutoOrderRepository.OpenDraft;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderService;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 자동 발주 (DUDU-42)
//  재고가 줄 때마다(비동기) 확인: 자동 발주가 켜진 재료 중 (재고 + 오고 있는 양) < 안전재고 인 것이 있으면
//    → 그 재료의 기본 거래처마다, 그 거래처에서 받는 재료 전부를 ml-python 으로 계산 (예측·발주량)
//    → 시킬 양이 있으면 그 거래처의 발주서 초안(DRAFT)을 만들거나, 아직 확정 안 된 자동 초안이 있으면 고침
//  확정은 항상 점주. 같은 거래처는 하루 한 번만 다시 계산 (주문마다 ml-python 을 부르지 않게)
//  설정 줄을 잠그고 하므로 한 가게에서 계산은 한 번에 하나씩 (초안이 두 장 생기지 않음)
@Slf4j
@Service
@RequiredArgsConstructor
public class AutoOrderService {
    private final AutoOrderRepository autoOrderRepository;
    private final AutoOrderClient autoOrderClient;
    private final PurchaseOrderService purchaseOrderService;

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
    // [목적] force=false: 재고가 줄 때 (트리거). 꺼져 있으면 아무것도 안 함, 같은 거래처는 하루 한 번
    //        force=true : 점주가 "지금 확인" (꺼져 있으면 400, 오늘 계산했어도 다시)
    @Transactional
    public RunResponse check(boolean force){
        boolean enabled = autoOrderRepository.lockAndCheckEnabled();
        if (!enabled){
            if (force){
                throw new BusinessException(StoreErrorCode.AUTO_ORDER_DISABLED);
            }
            return new RunResponse(false, List.of());
        }
        List<AutoOrderCandidate> all = autoOrderRepository.findCandidates();
        Map<Long, List<AutoOrderCandidate>> triggeredBySupplier = all.stream()
                .filter(c -> c.ready() && c.belowSafety())
                .collect(Collectors.groupingBy(AutoOrderCandidate::supplierId, LinkedHashMap::new, Collectors.toList()));
        if (triggeredBySupplier.isEmpty()){
            return new RunResponse(true, List.of());
        }
        LocalDate today = LocalDate.now();
        List<RunResult> results = new ArrayList<>();
        for (Map.Entry<Long, List<AutoOrderCandidate>> e : triggeredBySupplier.entrySet()){
            results.add(planSupplier(e.getKey(), e.getValue(), all, today, force));
        }
        return new RunResponse(true, results);
    }

    private RunResult planSupplier(Long supplierId, List<AutoOrderCandidate> triggered, List<AutoOrderCandidate> all,
                                   LocalDate today, boolean force){
        AutoOrderCandidate first = triggered.get(0);
        List<String> names = triggered.stream().map(AutoOrderCandidate::name).toList();
        OpenDraft draft = autoOrderRepository.findOpenDraft(supplierId).orElse(null);
        // 오늘 이 거래처를 계산했고, 지금 안전재고 밑인 재료가 모두 그때 이미 발주량에 들어갔으면 다시 계산하지 않음
        //  (주문마다 ml-python 을 부르지 않게). 새로 내려간 재료가 있으면 다시 계산해서 초안에 더함
        LocalDate last = autoOrderRepository.findLastPlannedOn(supplierId).orElse(null);
        if (!force && today.equals(last)
                && autoOrderRepository.findOrderedToday(supplierId, today).containsAll(
                        triggered.stream().map(AutoOrderCandidate::ingredientId).toList())){
            return new RunResult(supplierId, first.supplierName(), "SKIPPED_TODAY", draft == null ? null : draft.purchaseOrderId(),
                    names, 0, null, "오늘 이미 초안에 넣었어요 (다시 하려면 지금 확인)");
        }

        // 이 거래처에서 받는 자동 발주 재료 = 계산 대상, 가게의 자동 발주 재료 전부 = 학습 데이터 (가게 하나에 모델 하나)
        List<AutoOrderCandidate> training = all.stream().filter(AutoOrderCandidate::autoOrderOn).toList();
        PlanRequest request = buildRequest(training, supplierId, today);
        PlanResult result;
        try{
            result = autoOrderClient.plan(request);
        } catch (RestClientException ex){
            log.warn("자동 발주 계산 실패 storeId={} supplierId={} : {}", TenantContext.get().storeId(), supplierId, ex.getMessage());
            return new RunResult(supplierId, first.supplierName(), "FAILED", draft == null ? null : draft.purchaseOrderId(),
                    names, 0, null, "예측 서버에 연결하지 못했어요");
        }

        Map<Long, AutoOrderCandidate> byId = all.stream().collect(Collectors.toMap(AutoOrderCandidate::ingredientId, c -> c));
        List<PurchaseOrderItemRequest> items = result.ingredients().stream()
                .filter(p -> p.packCount() != null && p.packCount() > 0)
                .map(p -> new PurchaseOrderItemRequest(p.ingredientId(), p.packCount().longValue()))
                .toList();

        Long purchaseOrderId = draft == null ? null : draft.purchaseOrderId();
        String action;
        if (items.isEmpty()){
            action = "NO_ORDER";
        } else {
            LocalDate expected = first.leadTimeDays() == null ? null : today.plusDays(first.leadTimeDays());
            String memo = "자동 발주 초안 · " + String.join(", ", names) + " 안전재고 아래";
            if (memo.length() > 255){
                memo = memo.substring(0, 255);
            }
            PurchaseOrderResponse po = purchaseOrderId == null
                    ? purchaseOrderService.create(new PurchaseOrderCreateRequest(supplierId, expected, memo, items))
                    : purchaseOrderService.update(purchaseOrderId, new PurchaseOrderUpdateRequest(expected, memo, items));
            action = purchaseOrderId == null ? "CREATED" : "UPDATED";
            purchaseOrderId = po.purchaseOrderId();
        }

        Long planId = autoOrderRepository.insertPlan(items.isEmpty() ? null : purchaseOrderId, supplierId, first.ingredientId(),
                result.modelAction());
        for (IngredientPlan p : result.ingredients()){
            AutoOrderCandidate c = byId.get(p.ingredientId());
            autoOrderRepository.insertPlanItem(planId, new AutoOrderPlanItemRow(p.ingredientId(), null, null, p.method(),
                    p.historyDays(), p.daily().size(), Math.round(p.forecastTotal()), joinDaily(p.daily()), c.stock(),
                    c.incoming(), c.safetyStock(), Math.round(p.orderQty()), p.packCount()));
        }
        log.info("자동 발주 storeId={} supplierId={} action={} items={} model={}", TenantContext.get().storeId(), supplierId,
                action, items.size(), result.modelAction());
        return new RunResult(supplierId, first.supplierName(), action, items.isEmpty() ? null : purchaseOrderId, names,
                items.size(), result.modelAction(), null);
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

    private static String joinDaily(List<Double> daily){
        String s = daily.stream().map(d -> String.valueOf(Math.round(d))).collect(Collectors.joining(","));
        return s.length() > 1000 ? s.substring(0, 1000) : s;
    }

    private static List<Long> splitDaily(String daily){
        if (daily == null || daily.isBlank()){
            return List.of();
        }
        return Arrays.stream(daily.split(",")).map(Long::parseLong).toList();
    }
}
