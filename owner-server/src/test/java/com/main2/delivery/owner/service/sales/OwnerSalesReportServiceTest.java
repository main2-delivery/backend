package com.main2.delivery.owner.service.sales;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.owner.dto.sales.SalesHourDto;
import com.main2.delivery.owner.dto.sales.SalesMenuDto;
import com.main2.delivery.owner.dto.sales.SalesReportDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.order.SalesStatuses;
import com.main2.delivery.owner.service.order.SettlementEstimator;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

// 매출 리포트 (DUDU-94): 일·주·월 묶기, 빈 칸 0 채우기, 객단가, 기간·단위·limit 검사, 남의 가게 403
@ExtendWith(MockitoExtension.class)
class OwnerSalesReportServiceTest {

    private static final Long OWNER_ID = 1L;
    private static final Long STORE_ID = 20L;

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock StoreOwnershipChecker storeOwnershipChecker;
    @Spy SettlementEstimator settlementEstimator = new SettlementEstimator(0.068, 0.03, 0.10);
    @InjectMocks OwnerSalesReportService service;

    private void assertError(Runnable call, ErrorCode errorCode) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }

    private void givenDaily(Object[]... rows) {
        given(orderRepository.sumSalesByDate(eq(STORE_ID), eq(SalesStatuses.COUNTED), any(), any()))
                .willReturn(List.of(rows));
    }

    @Test
    @DisplayName("일 단위: 기간의 모든 날짜가 한 칸씩 나오고, 매출이 없는 날은 0, 객단가는 매출 ÷ 주문 수")
    void reportByDay() {
        givenDaily(new Object[]{LocalDate.of(2026, 12, 1), 2L, 50000L},
                new Object[]{LocalDate.of(2026, 12, 3), 3L, 70000L});

        SalesReportDto report = service.getReport(OWNER_ID, STORE_ID, "day",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));

        verify(storeOwnershipChecker).checkMyStore(OWNER_ID, STORE_ID);
        assertThat(report.getRows()).hasSize(3);
        assertThat(report.getRows()).extracting("salesAmount").containsExactly(50000L, 0L, 70000L);
        assertThat(report.getRows().get(0).getAverageOrderAmount()).isEqualTo(25000);
        assertThat(report.getRows().get(1).getAverageOrderAmount()).isZero();      // 주문 0건이면 0 (0으로 안 나눔)
        assertThat(report.getRows().get(2).getAverageOrderAmount()).isEqualTo(23333);   // 70000 ÷ 3 = 23333.3
        assertThat(report.getTotalOrderCount()).isEqualTo(5);
        assertThat(report.getTotalSalesAmount()).isEqualTo(120000);
        assertThat(report.getAverageOrderAmount()).isEqualTo(24000);
        assertThat(report.getSettlement().getExpectedPayout()).isEqualTo(107064);   // 오늘 요약과 같은 공식
    }

    @Test
    @DisplayName("주 단위: 월~일로 묶고, 기간 처음·끝의 잘린 주는 기간 안 날짜만 담는다")
    void reportByWeek() {
        // 2026-12-02(수) ~ 12-15(화): [12-02~12-06] [12-07~12-13] [12-14~12-15]
        givenDaily(new Object[]{LocalDate.of(2026, 12, 2), 1L, 10000L},
                new Object[]{LocalDate.of(2026, 12, 6), 1L, 20000L},     // 일요일 → 첫 주
                new Object[]{LocalDate.of(2026, 12, 7), 2L, 30000L},     // 월요일 → 둘째 주
                new Object[]{LocalDate.of(2026, 12, 15), 1L, 5000L});

        SalesReportDto report = service.getReport(OWNER_ID, STORE_ID, "week",
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 15));

        assertThat(report.getRows()).extracting("periodStart").containsExactly(
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14));
        assertThat(report.getRows()).extracting("periodEnd").containsExactly(
                LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 15));
        assertThat(report.getRows()).extracting("salesAmount").containsExactly(30000L, 30000L, 5000L);
        assertThat(report.getRows()).extracting("orderCount").containsExactly(2L, 2L, 1L);
    }

    @Test
    @DisplayName("월 단위: 1일~말일로 묶고, 해가 바뀌어도 달마다 한 칸")
    void reportByMonth() {
        givenDaily(new Object[]{LocalDate.of(2026, 11, 30), 1L, 10000L},
                new Object[]{LocalDate.of(2026, 12, 1), 2L, 40000L},
                new Object[]{LocalDate.of(2026, 12, 31), 1L, 20000L},
                new Object[]{LocalDate.of(2027, 1, 5), 1L, 7000L});

        SalesReportDto report = service.getReport(OWNER_ID, STORE_ID, "MONTH",   // 대소문자 무시
                LocalDate.of(2026, 11, 15), LocalDate.of(2027, 1, 10));

        assertThat(report.getUnit()).isEqualTo("month");
        assertThat(report.getRows()).extracting("periodStart").containsExactly(
                LocalDate.of(2026, 11, 15), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));
        assertThat(report.getRows()).extracting("periodEnd").containsExactly(
                LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 10));
        assertThat(report.getRows()).extracting("salesAmount").containsExactly(10000L, 60000L, 7000L);
    }

    @Test
    @DisplayName("기간을 안 주면 오늘 포함 최근 30일을, 시작일 0시 ~ 종료일 다음 날 0시 미만, 배달 완료만 조회한다")
    void reportDefaultPeriod() {
        OwnerSalesReportService fixed = spy(service);
        doReturn(LocalDate.of(2026, 12, 13)).when(fixed).today();

        SalesReportDto report = fixed.getReport(OWNER_ID, STORE_ID, "day", null, null);

        assertThat(report.getFrom()).isEqualTo(LocalDate.of(2026, 11, 14));
        assertThat(report.getTo()).isEqualTo(LocalDate.of(2026, 12, 13));
        assertThat(report.getRows()).hasSize(30);
        verify(orderRepository).sumSalesByDate(STORE_ID, SalesStatuses.COUNTED,
                LocalDateTime.of(2026, 11, 14, 0, 0), LocalDateTime.of(2026, 12, 14, 0, 0));
    }

    @Test
    @DisplayName("기간이 거꾸로이거나 366일을 넘으면 400, 단위가 틀리면 400")
    void reportInvalid() {
        LocalDate day = LocalDate.of(2026, 12, 1);
        assertError(() -> service.getReport(OWNER_ID, STORE_ID, "day", day, day.minusDays(1)), OwnerErrorCode.SALES_INVALID_PERIOD);
        assertError(() -> service.getReport(OWNER_ID, STORE_ID, "day", day.minusDays(366), day), OwnerErrorCode.SALES_INVALID_PERIOD);
        assertError(() -> service.getReport(OWNER_ID, STORE_ID, "year", day, day), OwnerErrorCode.SALES_INVALID_UNIT);
        // 딱 366일(365일 차이)은 허용
        assertThat(service.getReport(OWNER_ID, STORE_ID, "month", day.minusDays(365), day).getRows()).isNotEmpty();
    }

    @Test
    @DisplayName("남의 가게면 403 STORE_NOT_OWNER 이고 DB 를 조회하지 않는다")
    void reportOtherStore() {
        willThrow(new BusinessException(OwnerErrorCode.STORE_NOT_OWNER))
                .given(storeOwnershipChecker).checkMyStore(OWNER_ID, STORE_ID);

        assertError(() -> service.getReport(OWNER_ID, STORE_ID, "day", null, null), OwnerErrorCode.STORE_NOT_OWNER);
        assertError(() -> service.getMenus(OWNER_ID, STORE_ID, null, null, 10), OwnerErrorCode.STORE_NOT_OWNER);
        assertError(() -> service.getHours(OWNER_ID, STORE_ID, null, null), OwnerErrorCode.STORE_NOT_OWNER);
        verify(orderRepository, never()).sumSalesByDate(any(), any(), any(), any());
    }

    @Test
    @DisplayName("메뉴별: 배달 완료 주문만, 많이 팔린 순으로 limit 개까지 순위를 붙인다. limit 이 1~50 밖이면 400")
    void menus() {
        given(orderItemRepository.sumByMenu(eq(STORE_ID), any(), any(), eq(SalesStatuses.COUNTED)))
                .willReturn(List.of(new Object[]{"후라이드", 9L, 162000L}, new Object[]{"양념", 6L, 114000L},
                        new Object[]{"치즈볼", 5L, 25000L}));

        List<SalesMenuDto> menus = service.getMenus(OWNER_ID, STORE_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), 2);

        assertThat(menus).hasSize(2);
        assertThat(menus).extracting("rank").containsExactly(1, 2);
        assertThat(menus.get(0).getName()).isEqualTo("후라이드");
        assertThat(menus.get(0).getQuantity()).isEqualTo(9);
        assertThat(menus.get(0).getSalesAmount()).isEqualTo(162000);
        assertError(() -> service.getMenus(OWNER_ID, STORE_ID, null, null, 0), OwnerErrorCode.SALES_INVALID_LIMIT);
        assertError(() -> service.getMenus(OWNER_ID, STORE_ID, null, null, 51), OwnerErrorCode.SALES_INVALID_LIMIT);
    }

    @Test
    @DisplayName("시간대별: 0~23시 24칸을 모두 주고, 주문이 없는 시간은 0")
    void hours() {
        given(orderRepository.sumSalesByHour(eq(STORE_ID), eq(SalesStatuses.COUNTED), any(), any()))
                .willReturn(List.of(new Object[]{12, 9L, 180000L}, new Object[]{18, 4L, 76000L}));

        List<SalesHourDto> hours = service.getHours(OWNER_ID, STORE_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7));

        assertThat(hours).hasSize(24);
        assertThat(hours).extracting("hour").startsWith(0, 1, 2).endsWith(22, 23);
        assertThat(hours.get(12).getOrderCount()).isEqualTo(9);
        assertThat(hours.get(12).getSalesAmount()).isEqualTo(180000);
        assertThat(hours.get(18).getOrderCount()).isEqualTo(4);
        assertThat(hours.get(3).getOrderCount()).isZero();
        assertThat(hours.get(3).getSalesAmount()).isZero();
    }
}
