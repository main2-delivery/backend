package com.main2.delivery.store.service.order;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.main2.delivery.store.event.OrderEventMessage;
import com.main2.delivery.store.repository.OrderDeductionRepository;
import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.repository.TenantRow;
import com.main2.delivery.store.service.autoorder.AutoOrderCheckEvent;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 주문 이벤트 → 재고. 어느 매장인지 정하고, 품목을 꺼내고, 실제 차감은 OrderDeductor(트랜잭션)에 맡김
//  - ORDER_ACCEPTED : 레시피대로 차감
//  - ORDER_CANCELED : 지금은 접수 전(PENDING)에만 취소 가능 → 뺀 적이 없으므로 할 일 없음
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderStockService {
    private final TenantRepository tenantRepository;
    private final OrderDeductor orderDeductor;
    private final OrderDeductionRepository orderDeductionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public void handle(OrderEventMessage event){
        // 가입 안 한(또는 해지한) 가게 → 무시 (예외를 던지면 재시도·DLQ 로 가므로 조용히 끝냄)
        TenantRow tenant = tenantRepository.findByStoreId(event.storeId())
                .filter(TenantRow::isActive)
                .orElse(null);
        if (tenant == null){
            log.debug("가입 안 한 가게의 주문 이벤트 무시 storeId={} orderId={}", event.storeId(), event.orderId());
            return;
        }
        CurrentTenant current = new CurrentTenant(tenant.storeId(), tenant.schemaName());

        switch (String.valueOf(event.eventType())){
            case "ORDER_ACCEPTED" -> {
                List<OrderItem> items = parseItems(event.payload());
                if (items == null){
                    // items 를 담기 전(배포 전)에 발행된 메시지 → 뺄 수 없음. 남겨 두면 DLQ 만 쌓이므로 기록만
                    log.warn("주문 품목이 없는 접수 이벤트 (차감 안 함) storeId={} orderId={}", event.storeId(), event.orderId());
                    return;
                }
                List<Long> crossed = TenantContext.call(current, () -> orderDeductor.deduct(event.orderId(), event.occurredAt(), items));
                // 차감은 끝났고(커밋됨), 안전재고 밑으로 떨어진 재료가 있을 때만 자동 발주 확인 (비동기, DUDU-42)
                if (!crossed.isEmpty()){
                    eventPublisher.publishEvent(new AutoOrderCheckEvent(tenant.storeId(), tenant.schemaName(), crossed));
                }
            }
            case "ORDER_CANCELED" -> TenantContext.run(current, () -> {
                if (orderDeductionRepository.exists(event.orderId())){
                    // 접수 후 취소가 생기면 여기서 원장(order_id)대로 복원 (지금 흐름에는 없음)
                    log.warn("차감한 주문의 취소 이벤트 - 복원은 아직 지원 안 함 storeId={} orderId={}", event.storeId(), event.orderId());
                }
            });
            default -> log.debug("재고와 상관없는 주문 이벤트 무시 type={}", event.eventType());
        }
    }

    // payload.items → [{menuId, quantity}]. items 가 아예 없으면 null, 잘못된 줄(번호 없음·개수 0 이하)은 건너뜀
    //  JSON 숫자는 Integer·Long 어느 쪽으로든 올 수 있어 Number 로 받음
    private static List<OrderItem> parseItems(Map<String, Object> payload){
        if (payload == null || !(payload.get("items") instanceof List<?> raw)){
            return null;
        }
        List<OrderItem> items = new ArrayList<>();
        for (Object o : raw){
            if (o instanceof Map<?, ?> m
                    && m.get("menuId") instanceof Number menuId
                    && m.get("quantity") instanceof Number qty
                    && qty.longValue() > 0){
                items.add(new OrderItem(menuId.longValue(), qty.longValue()));
            }
        }
        return items;
    }
}
