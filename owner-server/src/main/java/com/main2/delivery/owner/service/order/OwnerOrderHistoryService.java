package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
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
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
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
    // 매출로 치는 상태: 접수 이후 (Sprint 1은 배달 완료 단계가 없어 접수 기준)
    private static final Set<OrderStatus> SALES = EnumSet.of(
            OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING, OrderStatus.DELIVERED);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;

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
        return OwnerOrderResponseDto.from(order, orderItemRepository.findByOrderId(orderId));
    }

    // 3. 오늘 요약 (상태별 GROUP BY 로 주문 수·매출·취소·거절, 어제 같은 시각과 비교, 시간대별·인기 메뉴·평균 조리 시간)
    public OwnerOrderTodaySummaryDto getTodaySummary(Long ownerId, Long storeId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        LocalDateTime now = now();
        LocalDateTime start = now.toLocalDate().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        // [주문 수, 매출, 취소, 거절]
        long[] today = sumByStatus(storeId, start, end);
        long[] yesterday = sumByStatus(storeId, start.minusDays(1), now.minusDays(1));

        List<OwnerOrderHourlyDto> hourly = new ArrayList<>();
        orderRepository.countByHour(storeId, start, end).forEach(row -> hourly.add(OwnerOrderHourlyDto.from(row)));
        hourly.sort(Comparator.comparingInt(OwnerOrderHourlyDto::getHour));

        List<OwnerPopularMenuDto> popularMenus = new ArrayList<>();
        List<Object[]> menuRows = orderItemRepository.sumByMenu(storeId, start, end, SALES);
        menuRows.stream().limit(POPULAR_MENU_COUNT).forEach(row -> popularMenus.add(OwnerPopularMenuDto.from(row)));

        return OwnerOrderTodaySummaryDto.builder()
                .date(start.toLocalDate())
                .orderCount(today[0])
                .salesAmount(today[1])
                .canceledCount(today[2])
                .rejectedCount(today[3])
                .yesterdayOrderCount(yesterday[0])
                .yesterdaySalesAmount(yesterday[1])
                .avgCookMinutes(avgCookMinutes(orderRepository.findCookTimes(storeId, start, end)))
                .hourly(hourly)
                .popularMenus(popularMenus)
                .build();
    }

    // 기간 상태별 합계 → [주문 수, 매출(접수 이후 상태), 고객 취소 수, 점주 거절 수]
    private long[] sumByStatus(Long storeId, LocalDateTime start, LocalDateTime end) {
        long[] result = new long[4];
        for (Object[] row : orderRepository.sumByStatus(storeId, start, end)) {
            OrderStatus rowStatus = (OrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            long amount = row[2] == null ? 0 : ((Number) row[2]).longValue();
            result[0] += count;
            if (SALES.contains(rowStatus)) {
                result[1] += amount;
            } else if (rowStatus == OrderStatus.CANCELED) {
                result[2] = count;
            } else if (rowStatus == OrderStatus.REJECTED) {
                result[3] = count;
            }
        }
        return result;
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
