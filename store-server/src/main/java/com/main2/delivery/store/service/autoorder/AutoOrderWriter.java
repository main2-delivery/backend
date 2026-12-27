package com.main2.delivery.store.service.autoorder;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.store.client.AutoOrderClient.IngredientPlan;
import com.main2.delivery.store.client.AutoOrderClient.PlanResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderItemRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderPlanItemRow;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.repository.PurchaseOrderItemRow;
import com.main2.delivery.store.repository.PurchaseOrderRepository;
import com.main2.delivery.store.repository.PurchaseOrderRow;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderService;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 자동 발주 계산 결과를 발주서 초안에 쓰기 (거래처 하나 = 한 트랜잭션, DUDU-42)
//  AutoOrderService 와 나눈 이유: @Transactional 은 다른 빈에서 불러야 적용됨. ml-python 호출은 트랜잭션 밖(서비스)에서 끝내고 여기로 옴
//  자동 발주가 잠그는 곳은 여기뿐이고, 잠그는 시간은 쓰는 동안(밀리초)만
//   1. 거래처 줄 잠금 (FOR UPDATE) → 같은 거래처 초안을 쓰는 계산끼리 한 줄로 → 초안이 두 장 생기지 않음
//   2. 열린 자동 초안이 있으면 발주서 줄 잠금 (FOR UPDATE) → 점주의 확정·수정과 겹치지 않음
//      잠근 뒤 상태 확인: 그 사이 확정·취소됐으면 고치지 않고 새 초안
//      잠근 뒤 품목 비교: 점주가 손댄 품목은 그대로 두고 자동 계산 그대로인 품목만 새 값으로 (아래 merge)
//  잠그는 순서는 거래처 → 발주서 (발주서 확정도 같은 순서라 서로 엇갈려 기다리지 않음)
@Slf4j
@Component
@RequiredArgsConstructor
public class AutoOrderWriter {
    private final AutoOrderRepository autoOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderService purchaseOrderService;

    // 계산 결과 한 거래처분
    public record SupplierPlan(Long supplierId, String supplierName, Integer leadTimeDays, List<AutoOrderCandidate> triggered,
                               Map<Long, AutoOrderCandidate> candidates, PlanResult result) {
        List<String> names(){
            return triggered.stream().map(AutoOrderCandidate::name).toList();
        }
    }

    @Transactional
    public RunResult save(SupplierPlan plan, LocalDate today){
        Long supplierId = plan.supplierId();
        if (!autoOrderRepository.lockSupplier(supplierId)){
            return result(plan, "FAILED", null, 0, "거래처가 삭제됐어요");
        }
        Map<Long, Long> packs = new LinkedHashMap<>();
        for (IngredientPlan p : plan.result().ingredients()){
            if (p.packCount() != null && p.packCount() > 0){
                packs.put(p.ingredientId(), p.packCount().longValue());
            }
        }

        Long purchaseOrderId = null;
        String action = "NO_ORDER";
        int itemCount = 0;
        if (!packs.isEmpty()){
            Long draftId = autoOrderRepository.findOpenDraftId(supplierId).orElse(null);
            if (draftId != null && lockedDraft(draftId)){
                Map<Long, Long> merged = merge(purchaseOrderRepository.findItems(draftId), lastPacks(draftId), packs);
                if (!merged.isEmpty()){
                    PurchaseOrderRow row = purchaseOrderRepository.findById(draftId).orElseThrow();
                    // 날짜·메모는 점주가 고쳤을 수 있어 그대로 둠
                    purchaseOrderService.update(draftId, new PurchaseOrderUpdateRequest(row.expectedDate(), row.memo(), items(merged)));
                    purchaseOrderId = draftId;
                    action = "UPDATED";
                    itemCount = merged.size();
                }
            } else {
                LocalDate expected = plan.leadTimeDays() == null ? null : today.plusDays(plan.leadTimeDays());
                String memo = "자동 발주 초안 · " + String.join(", ", plan.names()) + " 안전재고 아래";
                if (memo.length() > 255){
                    memo = memo.substring(0, 255);
                }
                purchaseOrderId = purchaseOrderService.create(new PurchaseOrderCreateRequest(supplierId, expected, memo, items(packs)))
                        .purchaseOrderId();
                action = "CREATED";
                itemCount = packs.size();
            }
        }

        Long planId = autoOrderRepository.insertPlan(purchaseOrderId, supplierId, plan.triggered().get(0).ingredientId(),
                plan.result().modelAction());
        for (IngredientPlan p : plan.result().ingredients()){
            AutoOrderCandidate c = plan.candidates().get(p.ingredientId());
            autoOrderRepository.insertPlanItem(planId, new AutoOrderPlanItemRow(p.ingredientId(), null, null, p.method(),
                    p.historyDays(), p.daily().size(), Math.round(p.forecastTotal()), joinDaily(p.daily()), c.stock(),
                    c.incoming(), c.safetyStock(), Math.round(p.orderQty()), p.packCount()));
        }
        return result(plan, action, purchaseOrderId, itemCount, null);
    }

    // 발주서 줄을 잠그고 아직 초안인지 (그 사이 점주가 확정·취소했으면 false → 새 초안)
    private boolean lockedDraft(Long draftId){
        return purchaseOrderRepository.findStatusForUpdate(draftId).map(s -> s == PurchaseOrderStatus.DRAFT).orElse(false);
    }

    // 이 초안을 마지막으로 쓴 자동 계산의 재료별 포장 수
    private Map<Long, Long> lastPacks(Long draftId){
        return autoOrderRepository.findLatestPlan(draftId)
                .map(p -> autoOrderRepository.findPlanItems(p.planId()).stream()
                        .collect(Collectors.toMap(AutoOrderPlanItemRow::ingredientId, AutoOrderPlanItemRow::packCount, (a, b) -> b)))
                .orElse(Map.of());
    }

    // [목적] 열린 초안 + 새 계산 → 저장할 품목 (재료 → 포장 수)
    //  지금 수량 == 마지막 자동 계산 수량 → 자동 그대로인 품목 → 새 계산 값 (새 계산에서 0이면 뺌)
    //  지금 수량 != 마지막 자동 계산 수량, 또는 자동 계산에 없던 품목 → 점주가 손댐 → 그대로
    //  마지막 자동 계산에 있었는데 지금 초안에 없음 → 점주가 뺌 → 다시 넣지 않음
    //  둘 다에 없던 재료 → 새로 추가
    static Map<Long, Long> merge(List<PurchaseOrderItemRow> current, Map<Long, Long> lastPacks, Map<Long, Long> newPacks){
        Map<Long, Long> out = new LinkedHashMap<>();
        Set<Long> inDraft = new HashSet<>();
        for (PurchaseOrderItemRow item : current){
            Long id = item.ingredientId();
            inDraft.add(id);
            Long last = lastPacks.get(id);
            boolean untouched = last != null && last == item.packCount();
            if (!untouched){
                out.put(id, item.packCount());
            } else if (newPacks.containsKey(id)){
                out.put(id, newPacks.get(id));
            }
        }
        for (Map.Entry<Long, Long> e : newPacks.entrySet()){
            Long id = e.getKey();
            boolean removedByOwner = !inDraft.contains(id) && lastPacks.getOrDefault(id, 0L) > 0;
            if (!out.containsKey(id) && !inDraft.contains(id) && !removedByOwner){
                out.put(id, e.getValue());
            }
        }
        return out;
    }

    private static List<PurchaseOrderItemRequest> items(Map<Long, Long> packs){
        return packs.entrySet().stream().map(e -> new PurchaseOrderItemRequest(e.getKey(), e.getValue())).toList();
    }

    private static RunResult result(SupplierPlan plan, String action, Long purchaseOrderId, int itemCount, String message){
        log.info("자동 발주 supplierId={} action={} items={} model={}", plan.supplierId(), action, itemCount, plan.result().modelAction());
        return new RunResult(plan.supplierId(), plan.supplierName(), action, purchaseOrderId, plan.names(), itemCount,
                plan.result().modelAction(), message);
    }

    private static String joinDaily(List<Double> daily){
        String s = daily.stream().map(d -> String.valueOf(Math.round(d))).collect(Collectors.joining(","));
        return s.length() > 1000 ? s.substring(0, 1000) : s;
    }
}
