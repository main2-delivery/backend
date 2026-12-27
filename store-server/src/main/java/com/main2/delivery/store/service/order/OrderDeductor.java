package com.main2.delivery.store.service.order;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientRepository.StockLevel;
import com.main2.delivery.store.repository.OrderDeductionRepository;
import com.main2.delivery.store.repository.RecipeLine;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 주문 하나의 재고 차감 (한 트랜잭션). 매장은 부르는 쪽이 TenantContext 로 정해 둠
//  돌려주는 값: 이 주문으로 안전재고 위에서 밑으로 떨어진 재료 (자동 발주 확인 대상, DUDU-42). 이미 밑이던 재료는 안 넣음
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
    public List<Long> deduct(Long orderId, Instant acceptedAt, List<OrderItem> items){
        // ① 처리 표시 먼저. 이미 있으면 같은 주문이 또 온 것 → 아무것도 안 함
        if (!orderDeductionRepository.markIfFirst(orderId, acceptedAt)){
            log.info("이미 차감한 주문 (중복 이벤트 무시) orderId={}", orderId);
            return List.of();
        }

        // ② 메뉴별 개수 합치기 (같은 메뉴가 두 줄로 와도 한 번에)
        Map<Long, Long> menuCounts = new HashMap<>();
        for (OrderItem item : items){
            menuCounts.merge(item.menuId(), item.quantity(), Math::addExact);
        }
        if (menuCounts.isEmpty()){
            return List.of();
        }
        // 메뉴별 판매 수 기록 (실사 보정이 구간별 판매 수로 메뉴별 실제 사용량을 추정). 레시피가 없는 메뉴도 남김
        orderDeductionRepository.insertItems(orderId, menuCounts);

        // ③ 재료별로 뺄 양 = Σ (레시피 사용량 × 메뉴 개수). TreeMap = 재료 번호순 → 여러 주문이 같은 순서로 잠가서 교착 상태 방지
        Map<Long, Long> needs = new TreeMap<>();
        for (RecipeLine line : recipeRepository.findLinesByMenuIds(List.copyOf(menuCounts.keySet()))){
            long amount = Math.multiplyExact(line.quantity(), menuCounts.get(line.menuId()));
            needs.merge(line.ingredientId(), amount, Math::addExact);
        }

        // ④ 재료마다: 원자적으로 빼고 → 바뀐 수량·안전재고 읽고 → 원장. 재고가 모자라면 마이너스 그대로 (사용자 결정)
        //    뺀 뒤 수량 + 뺀 양 = 빼기 전 수량 → 안전재고 위에서 밑으로 떨어졌으면 자동 발주 확인 대상
        List<Long> crossed = new ArrayList<>();
        for (Map.Entry<Long, Long> need : needs.entrySet()){
            Long ingredientId = need.getKey();
            long quantity = need.getValue();
            if (ingredientRepository.addStock(ingredientId, -quantity) == 0){
                // 삭제된 메뉴의 레시피에 있던, 이미 삭제된 재료 → 뺄 재고가 없음
                log.warn("삭제된 재료라 차감 건너뜀 orderId={} ingredientId={}", orderId, ingredientId);
                continue;
            }
            StockLevel level = ingredientRepository.findLevelForUpdate(ingredientId).orElseThrow();
            long stockAfter = level.stock();
            stockLedgerRepository.insert(StockLedgerEntry.deduct(ingredientId, quantity, stockAfter, orderId));
            if (StockLevel.crossedBelow(stockAfter + quantity, stockAfter, level.safetyStock())){
                crossed.add(ingredientId);
            }
        }
        log.info("주문 재고 차감 orderId={} 메뉴 {}종 재료 {}종 안전재고 밑으로 {}종", orderId, menuCounts.size(), needs.size(), crossed.size());
        return crossed;
    }
}
