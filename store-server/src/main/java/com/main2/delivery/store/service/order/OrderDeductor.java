package com.main2.delivery.store.service.order;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.OrderDeductionRepository;
import com.main2.delivery.store.repository.RecipeLine;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 주문 하나의 재고 차감 (한 트랜잭션). 매장은 부르는 쪽이 TenantContext 로 정해 둠
//  OrderStockService 와 나눈 이유: @Transactional 은 다른 빈에서 불러야 적용됨 (같은 클래스 안 호출은 프록시를 안 거침)
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderDeductor {
    private final OrderDeductionRepository orderDeductionRepository;
    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    private final StockLedgerRepository stockLedgerRepository;

    @Transactional
    public void deduct(Long orderId, Instant acceptedAt, List<OrderItem> items){
        // ① 처리 표시 먼저. 이미 있으면 같은 주문이 또 온 것 → 아무것도 안 함
        if (!orderDeductionRepository.markIfFirst(orderId, acceptedAt)){
            log.info("이미 차감한 주문 (중복 이벤트 무시) orderId={}", orderId);
            return;
        }

        // ② 메뉴별 개수 합치기 (같은 메뉴가 두 줄로 와도 한 번에)
        Map<Long, Long> menuCounts = new HashMap<>();
        for (OrderItem item : items){
            menuCounts.merge(item.menuId(), item.quantity(), Math::addExact);
        }
        if (menuCounts.isEmpty()){
            return;
        }
        // 메뉴별 판매 수 기록 (실사 보정이 구간별 판매 수로 메뉴별 실제 사용량을 추정). 레시피가 없는 메뉴도 남김
        orderDeductionRepository.insertItems(orderId, menuCounts);

        // ③ 재료별로 뺄 양 = Σ (레시피 사용량 × 메뉴 개수). TreeMap = 재료 번호순 → 여러 주문이 같은 순서로 잠가서 교착 상태 방지
        Map<Long, Long> needs = new TreeMap<>();
        for (RecipeLine line : recipeRepository.findLinesByMenuIds(List.copyOf(menuCounts.keySet()))){
            long amount = Math.multiplyExact(line.quantity(), menuCounts.get(line.menuId()));
            needs.merge(line.ingredientId(), amount, Math::addExact);
        }

        // ④ 재료마다: 원자적으로 빼고 → 바뀐 수량 읽고 → 원장. 재고가 모자라면 마이너스 그대로 (사용자 결정)
        for (Map.Entry<Long, Long> need : needs.entrySet()){
            Long ingredientId = need.getKey();
            long quantity = need.getValue();
            if (ingredientRepository.addStock(ingredientId, -quantity) == 0){
                // 삭제된 메뉴의 레시피에 있던, 이미 삭제된 재료 → 뺄 재고가 없음
                log.warn("삭제된 재료라 차감 건너뜀 orderId={} ingredientId={}", orderId, ingredientId);
                continue;
            }
            long stockAfter = ingredientRepository.findStockForUpdate(ingredientId).orElseThrow();
            stockLedgerRepository.insert(StockLedgerEntry.deduct(ingredientId, quantity, stockAfter, orderId));
        }
        log.info("주문 재고 차감 orderId={} 메뉴 {}종 재료 {}종", orderId, menuCounts.size(), needs.size());
    }
}
