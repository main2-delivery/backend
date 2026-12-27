package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryItemDto;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderHourlyDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.dto.order.OwnerPopularMenuDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.kitchen.AutoAction;
import com.main2.delivery.owner.service.kitchen.CookingPredictionService;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 점주 주문 내역·주문 상세·오늘 요약 (읽기 전용. 주문은 고객 서버가 만들고 업주 서버는 상태만 바꿈)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerOrderHistoryService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int MAX_PERIOD_DAYS = 31;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int POPULAR_MENU_COUNT = 5;
    // 오늘 요약 매출 기준 (12-27 변경): 접수 이후 주문(접수~배달 완료)의 메뉴 금액 — 인기 메뉴 금액과 같은 기준
    //   (이전: 배달 완료만, DUDU-87). 취소·거절·접수 대기는 매출 아님. 기간 매출 리포트는 그대로 배달 완료 기준
    private static final Set<OrderStatus> ACCEPTED_AFTER = EnumSet.of(
            OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING, OrderStatus.DELIVERED);
    // 진행 중: 아직 매출은 아니지만 "진행 중 n건 · ○원"으로 따로 보여 줌
    private static final Set<OrderStatus> IN_PROGRESS = EnumSet.of(
            OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING);
    // 결제가 안 끝난 주문: 주문 수에도 넣지 않음
    private static final Set<OrderStatus> UNPAID = EnumSet.of(OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_EXPIRED);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final SettlementEstimator settlementEstimator;
    private final SimulationSpeed simulationSpeed;
    private final CookingPredictionRepository cookingPredictionRepository;
    private final AutoAction autoAction;
    private final CookingPredictionService cookingPredictionService;

    // 기간 안 주문을 상태별로 나눠 담은 합계 (오늘 요약 계산용)
    private record StatusTotals(long orderCount, long deliveredCount, long salesAmount,
                                long inProgressCount, long inProgressAmount, long canceledAmount,
                                long canceledCount, long rejectedCount) {
    }

    // 1. 주문 내역 (기간·상태 필터 + 페이지, 최근 주문부터). 기간을 안 주면 오늘 포함 최근 7일
    public OwnerOrderHistoryResponseDto getHistory(Long ownerId, Long storeId, LocalDate from, LocalDate to,
                                                   String status, int page, int size) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        LocalDate end = to == null ? today() : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= MAX_PERIOD_DAYS) {
            throw new BusinessException(OwnerErrorCode.ORDER_INVALID_PERIOD);
        }
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(OwnerErrorCode.ORDER_INVALID_PAGE);
        }
        OrderStatus orderStatus = toStatus(status);

        // 종료일은 그날 끝까지 포함하도록 다음 날 0시 "미만"으로 조회
        LocalDateTime startAt = start.atStartOfDay();
        LocalDateTime endAt = end.plusDays(1).atStartOfDay();
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<OrderEntity> result = orderStatus == null
                ? orderRepository.findHistory(storeId, startAt, endAt, pageRequest)
                : orderRepository.findHistoryByStatus(storeId, orderStatus, startAt, endAt, pageRequest);

        Map<Long, List<OrderItemEntity>> itemsByOrder = findItemsByOrder(result.getContent());
        List<OwnerOrderHistoryItemDto> orders = new ArrayList<>();
        result.getContent().forEach(order ->
                orders.add(OwnerOrderHistoryItemDto.from(order, itemsByOrder.getOrDefault(order.getId(), List.of()))));
        return OwnerOrderHistoryResponseDto.from(result, orders);
    }

    // 2. 주문 상세 (주문 시점 메뉴 이름·가격, 요청사항, 금액, 상태별 시각)
    public OwnerOrderResponseDto getDetail(Long ownerId, Long orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.ORDER_NOT_FOUND));
        if (!storeOwnershipChecker.isMine(order.getStore(), ownerId)) {
            throw new BusinessException(OwnerErrorCode.ORDER_NOT_OWNER);
        }
        CookingPredictionEntity prediction = cookingPredictionRepository.findById(orderId).orElse(null);
        return OwnerOrderResponseDto.from(order, orderItemRepository.findByOrderId(orderId), simulationSpeed.speed())
                .withPrediction(prediction, autoAction.plan(prediction),
                        prediction == null ? cookingPredictionService.predictionWaitMillis(order) : 0);   // 추천 시간·자동 접수 여부 (DUDU-118)
    }

    // 3. 오늘 요약 (DUDU-87): 상태별 GROUP BY 한 번으로 주문 수·매출·진행 중·취소·거절을 구하고,
    //    매출로 예상 입금액을 계산. 어제 같은 시각과 비교, 시간대별·인기 메뉴·평균 조리 시간
    //    "오늘" = 주문 시각(created_at)이 오늘 0시 이상 ~ 내일 0시 미만 (23:59 주문은 오늘, 0:00 주문은 내일)
    public OwnerOrderTodaySummaryDto getTodaySummary(Long ownerId, Long storeId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        LocalDateTime now = now();
        LocalDateTime start = now.toLocalDate().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        StatusTotals today = sumByStatus(storeId, start, end);
        StatusTotals yesterday = sumByStatus(storeId, start.minusDays(1), now.minusDays(1));

        List<OwnerOrderHourlyDto> hourly = new ArrayList<>();
        orderRepository.countByHour(storeId, start, end, UNPAID).forEach(row -> hourly.add(OwnerOrderHourlyDto.from(row)));
        hourly.sort(Comparator.comparingInt(OwnerOrderHourlyDto::getHour));

        List<OwnerPopularMenuDto> popularMenus = new ArrayList<>();
        List<Object[]> menuRows = orderItemRepository.sumByMenu(storeId, start, end, ACCEPTED_AFTER);
        menuRows.stream().limit(POPULAR_MENU_COUNT).forEach(row -> popularMenus.add(OwnerPopularMenuDto.from(row)));

        return OwnerOrderTodaySummaryDto.builder()
                .date(start.toLocalDate())
                .orderCount(today.orderCount())
                .deliveredCount(today.deliveredCount())
                .salesAmount(today.salesAmount())
                .inProgressCount(today.inProgressCount())
                .inProgressAmount(today.inProgressAmount())
                .canceledCount(today.canceledCount())
                .rejectedCount(today.rejectedCount())
                .canceledAmount(today.canceledAmount())
                .yesterdayOrderCount(yesterday.orderCount())
                .yesterdaySalesAmount(yesterday.salesAmount())
                // 점주 부담 할인은 아직 없어서 0 (쿠폰은 지환 작업 후 추가)
                .settlement(settlementEstimator.estimate(today.salesAmount(), 0))
                .avgCookMinutes(avgCookMinutes(orderRepository.findCookTimes(storeId, start, end)))
                .hourly(hourly)
                .popularMenus(popularMenus)
                .build();
    }

    // 기간 상태별 합계를 매출 기준대로 나눠 담는다
    // 취소·환불: 상태를 그때그때 다시 세므로 접수 후 고객 취소(환불)·거절된 주문은 다음 조회부터 매출에서 빠지고 취소 금액으로 옮겨감
    // - 결제 대기·결제 만료: 어디에도 넣지 않음 (주문 수에서도 제외)
    // - 접수 이후(접수~배달 완료): 매출 / 배달 완료 건수 · 진행 중은 따로 / 취소·거절: 건수만
    private StatusTotals sumByStatus(Long storeId, LocalDateTime start, LocalDateTime end) {
        long orderCount = 0, deliveredCount = 0, salesAmount = 0;
        long inProgressCount = 0, inProgressAmount = 0, canceledCount = 0, rejectedCount = 0, canceledAmount = 0;
        for (Object[] row : orderRepository.sumByStatus(storeId, start, end)) {
            OrderStatus rowStatus = (OrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            long amount = row[2] == null ? 0 : ((Number) row[2]).longValue();
            if (UNPAID.contains(rowStatus)) {
                continue;
            }
            orderCount += count;
            if (ACCEPTED_AFTER.contains(rowStatus)) {
                salesAmount += amount;
            }
            if (rowStatus == OrderStatus.DELIVERED) {
                deliveredCount += count;
            } else if (IN_PROGRESS.contains(rowStatus)) {
                inProgressCount += count;
                inProgressAmount += amount;
            } else if (rowStatus == OrderStatus.CANCELED) {
                canceledCount += count;
                canceledAmount += amount;
            } else if (rowStatus == OrderStatus.REJECTED) {
                rejectedCount += count;
                canceledAmount += amount;
            }
        }
        return new StatusTotals(orderCount, deliveredCount, salesAmount,
                inProgressCount, inProgressAmount, canceledAmount, canceledCount, rejectedCount);
    }

    // 접수 → 조리 완료 걸린 시간의 평균(분, 반올림). 조리 완료 주문이 없으면 null
    private Integer avgCookMinutes(List<Object[]> cookTimes) {
        if (cookTimes.isEmpty()) {
            return null;
        }
        long totalSeconds = 0;
        for (Object[] row : cookTimes) {
            totalSeconds += Duration.between((LocalDateTime) row[0], (LocalDateTime) row[1]).getSeconds();
        }
        return (int) Math.round(totalSeconds / 60.0 / cookTimes.size());
    }

    // 상태 문자열 → enum (안 주면 전체)
    private OrderStatus toStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(OwnerErrorCode.ORDER_INVALID_STATUS);
        }
    }

    // 주문들의 메뉴를 IN 쿼리 한 번으로 가져와 주문별로 묶는다 (N+1 방지)
    private Map<Long, List<OrderItemEntity>> findItemsByOrder(List<OrderEntity> orders) {
        Map<Long, List<OrderItemEntity>> itemsByOrder = new HashMap<>();
        if (orders.isEmpty()) {
            return itemsByOrder;
        }
        List<Long> orderIds = new ArrayList<>();
        orders.forEach(order -> orderIds.add(order.getId()));
        orderItemRepository.findByOrderIdIn(orderIds).forEach(item ->
                itemsByOrder.computeIfAbsent(item.getOrder().getId(), key -> new ArrayList<>()).add(item));
        return itemsByOrder;
    }

    // 지금 시각·오늘 날짜 (DB 접속 시간대와 같은 한국 시간 기준)
    LocalDateTime now() {
        return LocalDateTime.now(KST);
    }

    LocalDate today() {
        return now().toLocalDate();
    }
}
