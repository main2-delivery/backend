package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryItemDto;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.store.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
    // 매출로 치는 상태: 접수 이후 (Sprint 1은 배달 완료 단계가 없어 접수 기준)
    private static final Set<OrderStatus> SALES = EnumSet.of(
            OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING, OrderStatus.DELIVERED);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final StoreService storeService;

    // 1. 주문 내역 (기간·상태 필터 + 페이지, 최근 주문부터). 기간을 안 주면 오늘 포함 최근 7일
    public OwnerOrderHistoryResponseDto getHistory(Long ownerId, Long storeId, LocalDate from, LocalDate to,
                                                   String status, int page, int size) {
        storeService.checkMyStore(ownerId, storeId);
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
        if (order.getStore().getOwner() == null || !order.getStore().getOwner().getId().equals(ownerId)) {
            throw new BusinessException(OwnerErrorCode.ORDER_NOT_OWNER);
        }
        return OwnerOrderResponseDto.from(order, orderItemRepository.findByOrderId(orderId));
    }

    // 3. 오늘 요약 (상태별 GROUP BY 한 번으로 주문 수·매출·취소·거절 계산)
    public OwnerOrderTodaySummaryDto getTodaySummary(Long ownerId, Long storeId) {
        storeService.checkMyStore(ownerId, storeId);
        LocalDate today = today();
        List<Object[]> rows = orderRepository.sumByStatus(storeId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());

        long orderCount = 0;
        long salesAmount = 0;
        long canceledCount = 0;
        long rejectedCount = 0;
        for (Object[] row : rows) {
            OrderStatus rowStatus = (OrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            long amount = row[2] == null ? 0 : ((Number) row[2]).longValue();
            orderCount += count;
            if (SALES.contains(rowStatus)) {
                salesAmount += amount;
            } else if (rowStatus == OrderStatus.CANCELED) {
                canceledCount = count;
            } else if (rowStatus == OrderStatus.REJECTED) {
                rejectedCount = count;
            }
        }
        return OwnerOrderTodaySummaryDto.builder()
                .date(today)
                .orderCount(orderCount)
                .salesAmount(salesAmount)
                .canceledCount(canceledCount)
                .rejectedCount(rejectedCount)
                .build();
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

    // 오늘 날짜 (DB 접속 시간대와 같은 한국 시간 기준)
    LocalDate today() {
        return LocalDate.now(KST);
    }
}
