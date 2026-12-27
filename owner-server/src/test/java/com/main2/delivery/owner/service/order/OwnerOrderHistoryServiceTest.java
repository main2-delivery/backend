package com.main2.delivery.owner.service.order;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.owner.dto.order.OwnerOrderHistoryResponseDto;
import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;
import com.main2.delivery.owner.service.kitchen.AutoAction;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import com.main2.delivery.common.simulation.SimulationSpeed;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

// 주문 내역·상세·오늘 요약 규칙 확인 (DB 없이 가짜 리포지토리로 실행)
@ExtendWith(MockitoExtension.class)
class OwnerOrderHistoryServiceTest {

    private static final Long OWNER_ID = 1L;
    private static final Long STORE_ID = 20L;

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock StoreOwnershipChecker storeOwnershipChecker;
    @Mock SimulationSpeed simulationSpeed;
    @Mock CookingPredictionRepository cookingPredictionRepository;
    @Mock AutoAction autoAction;
    // 계산 부품은 가짜 대신 진짜를 넣어 예상 입금액까지 확인 (12-11 확정 값)
    @Spy SettlementEstimator settlementEstimator = new SettlementEstimator(0.068, 0.03, 0.10);
    @InjectMocks OwnerOrderHistoryService service;

    private OrderEntity order(Long ownerId) {
        OwnerEntity owner = mock(OwnerEntity.class);
        lenient().when(owner.getId()).thenReturn(ownerId);
        StoreEntity store = StoreEntity.builder().owner(owner).storeName("띱치킨").address("안양시")
                .lat(BigDecimal.ONE).lng(BigDecimal.ONE).build();
        ReflectionTestUtils.setField(store, "id", STORE_ID);
        OrderEntity order = OrderEntity.builder().orderKey("k-1").user(mock(UserEntity.class)).store(store)
                .menuAmount(20000).deliveryFee(3000).deliveryAddress("안양시").requestNote("문 앞에 놔 주세요")
                .deliveryLat(BigDecimal.ONE).deliveryLng(BigDecimal.ONE).paymentMethod("CARD").build();
        ReflectionTestUtils.setField(order, "id", 10L);
        order.setStatus(OrderStatus.ACCEPTED);
        return order;
    }

    private OrderItemEntity item(OrderEntity order, String menuName) {
        OrderItemEntity item = mock(OrderItemEntity.class);
        given(item.getOrder()).willReturn(order);
        lenient().when(item.getMenuName()).thenReturn(menuName);
        return item;
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("기간·상태를 주면 시작일 0시 ~ 종료일 다음 날 0시 미만, 그 상태로만 최근 순 조회한다")
    void historyWithFilter() {
        OrderEntity order = order(OWNER_ID);
        given(orderRepository.findHistoryByStatus(eq(STORE_ID), eq(OrderStatus.ACCEPTED), any(), any(), any()))
                .willReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 20), 1));
        List<OrderItemEntity> items = List.of(item(order, "후라이드"), item(order, "양념"), item(order, "콜라"));
        given(orderItemRepository.findByOrderIdIn(List.of(10L))).willReturn(items);

        OwnerOrderHistoryResponseDto result = service.getHistory(OWNER_ID, STORE_ID,
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 30), "accepted", 0, 20);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(orderRepository).findHistoryByStatus(eq(STORE_ID), eq(OrderStatus.ACCEPTED), start.capture(), end.capture(), pageable.capture());
        assertThat(start.getValue()).isEqualTo(LocalDateTime.of(2026, 11, 25, 0, 0));
        assertThat(end.getValue()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        verify(orderRepository, never()).findHistory(any(), any(), any(), any());
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getOrders().get(0).getMenuSummary()).isEqualTo("후라이드 외 2개");
        assertThat(result.getOrders().get(0).getItemCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("기간·상태를 안 주면 오늘 포함 최근 7일, 전체 상태로 조회한다")
    void historyDefault() {
        given(orderRepository.findHistory(eq(STORE_ID), any(), any(), any())).willReturn(new PageImpl<>(List.of()));

        service.getHistory(OWNER_ID, STORE_ID, null, null, null, 0, 20);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(orderRepository).findHistory(eq(STORE_ID), start.capture(), end.capture(), any());
        LocalDate today = service.today();
        assertThat(start.getValue()).isEqualTo(today.minusDays(6).atStartOfDay());
        assertThat(end.getValue()).isEqualTo(today.plusDays(1).atStartOfDay());
    }

    @Test
    @DisplayName("기간이 거꾸로이거나 31일을 넘거나, 상태·페이지 값이 틀리면 400")
    void historyInvalidInput() {
        LocalDate day = LocalDate.of(2026, 11, 30);
        assertError(() -> service.getHistory(OWNER_ID, STORE_ID, day, day.minusDays(1), null, 0, 20), OwnerErrorCode.ORDER_INVALID_PERIOD);
        assertError(() -> service.getHistory(OWNER_ID, STORE_ID, day.minusDays(31), day, null, 0, 20), OwnerErrorCode.ORDER_INVALID_PERIOD);
        assertError(() -> service.getHistory(OWNER_ID, STORE_ID, day, day, "DONE", 0, 20), OwnerErrorCode.ORDER_INVALID_STATUS);
        assertError(() -> service.getHistory(OWNER_ID, STORE_ID, day, day, null, -1, 20), OwnerErrorCode.ORDER_INVALID_PAGE);
        assertError(() -> service.getHistory(OWNER_ID, STORE_ID, day, day, null, 0, 51), OwnerErrorCode.ORDER_INVALID_PAGE);
    }

    @Test
    @DisplayName("다른 가게 주문 상세는 403, 없는 주문은 404")
    void detailNotMine() {
        OrderEntity order = order(2L);
        given(orderRepository.findById(10L)).willReturn(Optional.of(order));
        given(orderRepository.findById(99L)).willReturn(Optional.empty());

        assertError(() -> service.getDetail(OWNER_ID, 10L), OwnerErrorCode.ORDER_NOT_OWNER);
        assertError(() -> service.getDetail(OWNER_ID, 99L), OwnerErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    @DisplayName("오늘 요약: 매출은 접수 이후 주문(접수~배달 완료)의 메뉴 금액, 접수 대기·취소·거절은 매출 아님")
    void todaySummary() {
        given(orderRepository.sumByStatus(eq(STORE_ID), any(), any())).willReturn(List.of(
                new Object[]{OrderStatus.PENDING, 1L, 15000L},
                new Object[]{OrderStatus.ACCEPTED, 2L, 40000L},
                new Object[]{OrderStatus.DELIVERING, 1L, 23000L},
                new Object[]{OrderStatus.DELIVERED, 8L, 120000L},
                new Object[]{OrderStatus.CANCELED, 1L, 18000L},
                new Object[]{OrderStatus.REJECTED, 2L, 30000L}));

        OwnerOrderTodaySummaryDto summary = service.getTodaySummary(OWNER_ID, STORE_ID);

        verify(storeOwnershipChecker).checkMyStore(OWNER_ID, STORE_ID);
        assertThat(summary.getOrderCount()).isEqualTo(15);
        assertThat(summary.getDeliveredCount()).isEqualTo(8);
        assertThat(summary.getSalesAmount()).isEqualTo(183000);        // 접수 40,000 + 배달 중 23,000 + 배달 완료 120,000 (대기 15,000 제외)
        assertThat(summary.getInProgressCount()).isEqualTo(4);          // 대기 1 + 접수 2 + 배달 중 1
        assertThat(summary.getInProgressAmount()).isEqualTo(78000);
        assertThat(summary.getCanceledCount()).isEqualTo(1);
        assertThat(summary.getRejectedCount()).isEqualTo(2);
        assertThat(summary.getCanceledAmount()).isEqualTo(48000);      // 취소 18,000 + 거절 30,000 = 매출에서 빠진 금액
        assertThat(summary.getAvgCookMinutes()).isNull();   // 조리 완료 주문이 없으면 null
    }

    @Test
    @DisplayName("오늘 요약: 결제 대기·결제 만료 주문은 주문 수에도 매출에도 넣지 않는다")
    void todaySummaryExcludesUnpaid() {
        given(orderRepository.sumByStatus(eq(STORE_ID), any(), any())).willReturn(List.of(
                new Object[]{OrderStatus.PAYMENT_PENDING, 3L, 50000L},
                new Object[]{OrderStatus.PAYMENT_EXPIRED, 2L, 30000L},
                new Object[]{OrderStatus.DELIVERED, 1L, 20000L}));

        OwnerOrderTodaySummaryDto summary = service.getTodaySummary(OWNER_ID, STORE_ID);

        assertThat(summary.getOrderCount()).isEqualTo(1);
        assertThat(summary.getSalesAmount()).isEqualTo(20000);
        assertThat(summary.getInProgressCount()).isZero();
    }

    @Test
    @DisplayName("오늘 요약: 매출로 예상 입금액을 계산한다 (120,000원 → 107,064원)")
    void todaySummarySettlement() {
        given(orderRepository.sumByStatus(eq(STORE_ID), any(), any())).willReturn(List.<Object[]>of(
                new Object[]{OrderStatus.DELIVERED, 8L, 120000L}));

        OwnerOrderTodaySummaryDto summary = service.getTodaySummary(OWNER_ID, STORE_ID);

        assertThat(summary.getSettlement().getCommissionFee()).isEqualTo(8160);
        assertThat(summary.getSettlement().getPaymentFee()).isEqualTo(3600);
        assertThat(summary.getSettlement().getVat()).isEqualTo(1176);
        assertThat(summary.getSettlement().getExpectedPayout()).isEqualTo(107064);
    }

    @Test
    @DisplayName("오늘 요약: 오늘 0시 이상 ~ 내일 0시 미만으로 조회해, 23:59 주문은 오늘이고 0:00 주문은 내일이다")
    void todaySummaryBoundary() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 11, 23, 59, 30);
        OwnerOrderHistoryService fixed = spy(service);
        doReturn(now).when(fixed).now();

        fixed.getTodaySummary(OWNER_ID, STORE_ID);

        // 저장소 쿼리는 createdAt >= start and createdAt < end → 12-11 23:59:59 는 포함, 12-12 00:00:00 은 제외
        LocalDateTime todayStart = LocalDateTime.of(2026, 12, 11, 0, 0);
        LocalDateTime tomorrowStart = LocalDateTime.of(2026, 12, 12, 0, 0);
        verify(orderRepository).sumByStatus(STORE_ID, todayStart, tomorrowStart);
        // 어제 비교는 어제 0시 ~ 어제 같은 시각까지
        verify(orderRepository).sumByStatus(STORE_ID, todayStart.minusDays(1), now.minusDays(1));
    }

    @Test
    @DisplayName("오늘 요약: 어제는 같은 시각까지만 비교하고, 시간대는 시 순서, 인기 메뉴는 5개까지, 평균 조리 시간은 분 단위")
    void todaySummaryDetail() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 14, 30);
        OwnerOrderHistoryService fixed = spy(service);
        doReturn(now).when(fixed).now();
        LocalDateTime todayStart = LocalDateTime.of(2026, 11, 29, 0, 0);
        given(orderRepository.sumByStatus(STORE_ID, todayStart, todayStart.plusDays(1)))
                .willReturn(List.<Object[]>of(new Object[]{OrderStatus.DELIVERED, 3L, 60000L}));
        given(orderRepository.sumByStatus(STORE_ID, todayStart.minusDays(1), now.minusDays(1)))
                .willReturn(List.<Object[]>of(new Object[]{OrderStatus.DELIVERED, 2L, 45000L}));
        given(orderRepository.countByHour(eq(STORE_ID), eq(todayStart), eq(todayStart.plusDays(1)), any()))
                .willReturn(List.of(new Object[]{13, 2L}, new Object[]{11, 1L}));
        given(orderItemRepository.sumByMenu(eq(STORE_ID), eq(todayStart), eq(todayStart.plusDays(1)), any()))
                .willReturn(List.of(new Object[]{"A", 9L, 90000L}, new Object[]{"B", 8L, 1L}, new Object[]{"C", 7L, 1L},
                        new Object[]{"D", 6L, 1L}, new Object[]{"E", 5L, 1L}, new Object[]{"F", 4L, 1L}));
        given(orderRepository.findCookTimes(STORE_ID, todayStart, todayStart.plusDays(1))).willReturn(List.of(
                new Object[]{now.minusMinutes(40), now.minusMinutes(28)},     // 12분
                new Object[]{now.minusMinutes(30), now.minusMinutes(11)}));   // 19분

        OwnerOrderTodaySummaryDto summary = fixed.getTodaySummary(OWNER_ID, STORE_ID);

        assertThat(summary.getDate()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(summary.getSalesAmount()).isEqualTo(60000);
        assertThat(summary.getYesterdayOrderCount()).isEqualTo(2);
        assertThat(summary.getYesterdaySalesAmount()).isEqualTo(45000);
        assertThat(summary.getHourly()).extracting("hour").containsExactly(11, 13);
        assertThat(summary.getPopularMenus()).hasSize(5);
        assertThat(summary.getPopularMenus().get(0).getName()).isEqualTo("A");
        assertThat(summary.getAvgCookMinutes()).isEqualTo(16);   // (12 + 19) / 2 = 15.5 → 16
    }
}
