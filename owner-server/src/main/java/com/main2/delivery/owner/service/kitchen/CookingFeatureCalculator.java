package com.main2.delivery.owner.service.kitchen;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.repository.kitchen.CookingFeatureRepository;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;

import lombok.RequiredArgsConstructor;

// 조리시간 예측 입력 13개 계산 (DUDU-118). 학습 노트북(DUDU-116)과 같은 정의
//   요일: 월=0 ~ 일=6, 주말 = 토·일, 피크 = 11~13시·17~20시
//   최근 10분 주문 수: 같은 가게, 이 주문 직전 10분 (시연 배속이면 실제 시간은 10분 ÷ 배속)
//   가게 최근 30건 중앙값·75%, 카테고리 최근 100건 중앙값: 이 주문 전에 끝난 주문만 (가상 분)
// 통계가 없으면(새 가게) 카테고리 값 → 그것도 없으면 학습 데이터 카테고리 중앙값으로 채움
@Component
@RequiredArgsConstructor
public class CookingFeatureCalculator {

    private static final Set<OrderStatus> COOKING = EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.COOKING);
    private static final Set<OrderStatus> PENDING = EnumSet.of(OrderStatus.PENDING);
    private static final Set<Integer> PEAK_HOURS = Set.of(11, 12, 13, 17, 18, 19, 20);
    private static final int STORE_SAMPLES = 30;
    private static final int CATEGORY_SAMPLES = 100;
    private static final double FALLBACK_P75_RATIO = 1.3;   // 가게 75% 값이 없을 때 중앙값 × 1.3
    private static final Long NO_ORDER = -1L;   // 시뮬레이션: 빼고 셀 주문 없음
    private static final long CATEGORY_CACHE_MILLIS = 60_000;   // 카테고리 통계는 1분 재사용 (주문마다 전체를 훑지 않게)

    // 학습 데이터(V2 합성 10만 건)의 카테고리별 조리 시간 중앙값. 1 치킨 ~ 14 아시안 (store_category 번호와 같음)
    private static final Map<Integer, Double> TRAIN_CATEGORY_MEDIAN = Map.ofEntries(
            Map.entry(1, 21.80), Map.entry(2, 15.57), Map.entry(3, 18.92), Map.entry(4, 23.63),
            Map.entry(5, 9.02), Map.entry(6, 18.43), Map.entry(7, 15.23), Map.entry(8, 20.12),
            Map.entry(9, 21.37), Map.entry(10, 24.23), Map.entry(11, 25.85), Map.entry(12, 8.47),
            Map.entry(13, 11.73), Map.entry(14, 16.40));

    private final CookingFeatureRepository repository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final SimulationSpeed simulationSpeed;
    private final Map<Integer, CategoryStat> categoryCache = new ConcurrentHashMap<>();

    // 주문 하나의 입력값. 읽기 트랜잭션 안에서 계산을 끝내고 돌려줌 → ml-python 호출(최대 2초)은 트랜잭션 밖에서
    // 없는 주문 → 빈 값. 카테고리가 없는 가게(분류 전) → features 가 null (예측 못 함, 접수 기록만)
    @Transactional(readOnly = true)
    public Optional<CookingInput> load(Long orderId) {
        OrderEntity order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return Optional.empty();
        }
        Long storeId = order.getStore().getId();
        if (order.getStore().getCategory() == null
                || !TRAIN_CATEGORY_MEDIAN.containsKey(order.getStore().getCategory().getId().intValue())) {
            return Optional.of(new CookingInput(orderId, storeId, order.getStatus(), null));
        }
        return Optional.of(new CookingInput(orderId, storeId, order.getStatus(),
                calculate(order, orderItemRepository.findByOrderId(orderId))));
    }

    // 지금 이 가게 조리 중(접수·조리) 주문 수, 이 주문은 빼고. 자동 접수 실행 직전 재확인용 (NewOrderCookingFlow.run)
    @Transactional(readOnly = true)
    public int cookingNow(Long storeId, Long orderId) {
        return (int) repository.countStoreOrders(storeId, COOKING, orderId);
    }

    // 관리자 시뮬레이터 (DUDU-116): 이 가게에 지금 메뉴 menuCount 개(각 1개)짜리 주문이 들어왔다고 보고 계산. 주문은 만들지 않음
    // 카테고리가 없는 가게 → 빈 값
    @Transactional(readOnly = true)
    public Optional<CookingFeatures> simulate(StoreEntity store, int menuCount, LocalDateTime at) {
        if (store.getCategory() == null || !TRAIN_CATEGORY_MEDIAN.containsKey(store.getCategory().getId().intValue())) {
            return Optional.empty();
        }
        return Optional.of(calculate(store, NO_ORDER, at, menuCount, menuCount));
    }

    private CookingFeatures calculate(OrderEntity order, List<OrderItemEntity> items) {
        LocalDateTime at = order.getCreatedAt() != null ? order.getCreatedAt() : LocalDateTime.now();
        int totalQuantity = items.stream().mapToInt(OrderItemEntity::getQuantity).sum();
        return calculate(order.getStore(), order.getId(), at, items.size(), totalQuantity);
    }

    private CookingFeatures calculate(StoreEntity storeEntity, Long orderId, LocalDateTime at, int menuCount, int totalQuantity) {
        int categoryId = storeEntity.getCategory().getId().intValue();
        Long storeId = storeEntity.getId();
        int cookingCount = (int) repository.countStoreOrders(storeId, COOKING, orderId);
        int pendingCount = (int) repository.countStoreOrders(storeId, PENDING, orderId);
        int hour = at.getHour();
        int dayOfWeek = at.getDayOfWeek().getValue() - 1;   // 월=0
        Duration tenMinutes = simulationSpeed.toReal(Duration.ofMinutes(10));
        long recent = repository.countStoreOrdersCreated(storeId, at.minus(tenMinutes), at);

        CategoryStat category = categoryStat(categoryId, at);
        List<Double> store = toDoubles(repository.recentStoreMinutes(storeId, at, STORE_SAMPLES));
        double storeMedian = store.isEmpty() ? category.median() : quantile(store, 0.5);
        double storeP75 = store.isEmpty() ? category.p75() : quantile(store, 0.75);

        Map<String, Object> f = new LinkedHashMap<>();
        f.put("category_id", categoryId);
        f.put("menu_count", Math.max(1, menuCount));
        f.put("total_quantity", Math.max(1, totalQuantity));
        f.put("cooking_order_count", cookingCount);
        f.put("pending_order_count", pendingCount);
        f.put("hour", hour);
        f.put("day_of_week", dayOfWeek);
        f.put("is_weekend", dayOfWeek >= 5 ? 1 : 0);
        f.put("is_peak_time", PEAK_HOURS.contains(hour) ? 1 : 0);
        f.put("recent_order_count_10m", (double) recent);
        f.put("store_median_30", round4(storeMedian));
        f.put("store_p75_30", round4(storeP75));
        f.put("category_median_100", round4(category.median()));
        return new CookingFeatures(f, cookingCount, storeMedian, storeP75, !store.isEmpty());
    }

    private CategoryStat categoryStat(int categoryId, LocalDateTime at) {
        long now = System.currentTimeMillis();
        CategoryStat cached = categoryCache.get(categoryId);
        if (cached != null && now - cached.loadedAt() < CATEGORY_CACHE_MILLIS) {
            return cached;
        }
        List<Double> values = toDoubles(repository.recentCategoryMinutes((long) categoryId, at, CATEGORY_SAMPLES));
        double median = values.isEmpty() ? TRAIN_CATEGORY_MEDIAN.get(categoryId) : quantile(values, 0.5);
        double p75 = values.isEmpty() ? median * FALLBACK_P75_RATIO : quantile(values, 0.75);
        CategoryStat stat = new CategoryStat(median, p75, now);
        categoryCache.put(categoryId, stat);
        return stat;
    }

    // numpy 기본(linear)과 같은 분위수: 정렬 후 (n-1)×q 위치를 앞뒤 값으로 보간
    static double quantile(List<Double> values, double q) {
        List<Double> sorted = new ArrayList<>(values);
        sorted.sort(Double::compare);
        double pos = (sorted.size() - 1) * q;
        int lower = (int) Math.floor(pos);
        int upper = (int) Math.ceil(pos);
        return sorted.get(lower) + (sorted.get(upper) - sorted.get(lower)) * (pos - lower);
    }

    private static List<Double> toDoubles(List<Number> numbers) {
        List<Double> result = new ArrayList<>();
        numbers.forEach(n -> {
            if (n != null && n.doubleValue() > 0) {
                result.add(n.doubleValue());
            }
        });
        return result;
    }

    private static double round4(double v) {
        return Math.round(v * 10_000) / 10_000.0;
    }

    private record CategoryStat(double median, double p75, long loadedAt) {
    }

    // 주문 번호·가게·지금 상태 + 입력값(없으면 null)
    public record CookingInput(Long orderId, Long storeId, OrderStatus status, CookingFeatures features) {
    }

    // features: ml-python 에 보낼 13개 / 나머지는 ml-python 이 실패했을 때 통계로 대신 판정하는 데 씀
    public record CookingFeatures(Map<String, Object> features, int cookingOrderCount,
            double storeMedian, double storeP75, boolean hasStoreHistory) {
    }
}
