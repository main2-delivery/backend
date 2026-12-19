package com.main2.delivery.owner.service.sales;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.sales.SalesHourDto;
import com.main2.delivery.owner.dto.sales.SalesMenuDto;
import com.main2.delivery.owner.dto.sales.SalesPeriodRowDto;
import com.main2.delivery.owner.dto.sales.SalesReportDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderItemRepository;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.order.SettlementEstimator;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 매출 리포트 (DUDU-94): 기간별(일·주·월)·메뉴별·시간대별. 읽기 전용
// 매출 기준은 오늘 요약(DUDU-87)과 같다: 배달 완료(DELIVERED) 주문의 메뉴 금액, 주문 시각(created_at) 기준 한국 시간
// 집계는 DB 의 GROUP BY 로 하고, 서비스는 주·월로 묶기와 빈 칸 채우기만 한다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerSalesReportService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final OrderStatus SALES_STATUS = OrderStatus.DELIVERED;
    private static final int DEFAULT_PERIOD_DAYS = 30;
    private static final int MAX_PERIOD_DAYS = 366;     // 1년까지 (월별 비교용)
    private static final int MAX_MENU_LIMIT = 50;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final SettlementEstimator settlementEstimator;

    // 조회 기간 (둘 다 포함)
    private record Period(LocalDate from, LocalDate to) {
        LocalDateTime startAt() {
            return from.atStartOfDay();
        }

        // 종료일은 그날 끝까지 포함하도록 다음 날 0시 "미만"으로 조회
        LocalDateTime endAt() {
            return to.plusDays(1).atStartOfDay();
        }
    }

    // 하루치 합계
    private record DailySales(long orderCount, long salesAmount) {
    }

    // 1. 기간별 매출
    public SalesReportDto getReport(Long ownerId, Long storeId, String unit, LocalDate from, LocalDate to) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        String reportUnit = toUnit(unit);
        Period period = toPeriod(from, to);

        // DB 가 날짜별로 묶어 준 결과를 날짜 → 합계 지도로
        Map<LocalDate, DailySales> daily = new HashMap<>();
        for (Object[] row : orderRepository.sumSalesByDate(storeId, SALES_STATUS, period.startAt(), period.endAt())) {
            daily.put(toLocalDate(row[0]), new DailySales(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }

        List<SalesPeriodRowDto> rows = toRows(reportUnit, period, daily);
        long totalOrderCount = 0;
        long totalSalesAmount = 0;
        for (SalesPeriodRowDto row : rows) {
            totalOrderCount += row.getOrderCount();
            totalSalesAmount += row.getSalesAmount();
        }
        return SalesReportDto.builder()
                .unit(reportUnit)
                .from(period.from())
                .to(period.to())
                .totalOrderCount(totalOrderCount)
                .totalSalesAmount(totalSalesAmount)
                .averageOrderAmount(average(totalSalesAmount, totalOrderCount))
                .settlement(settlementEstimator.estimate(totalSalesAmount, 0))
                .rows(rows)
                .build();
    }

    // 2. 메뉴별 판매량 (상위 limit 개)
    public List<SalesMenuDto> getMenus(Long ownerId, Long storeId, LocalDate from, LocalDate to, int limit) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        if (limit < 1 || limit > MAX_MENU_LIMIT) {
            throw new BusinessException(OwnerErrorCode.SALES_INVALID_LIMIT);
        }
        Period period = toPeriod(from, to);
        // 쿼리가 많이 팔린 순으로 정렬해 주므로 앞에서부터 limit 개만 순위를 붙여 담는다
        List<Object[]> menuRows = orderItemRepository.sumByMenu(storeId, period.startAt(), period.endAt(), List.of(SALES_STATUS));
        List<SalesMenuDto> menus = new ArrayList<>();
        for (int i = 0; i < menuRows.size() && i < limit; i++) {
            menus.add(SalesMenuDto.of(i + 1, menuRows.get(i)));
        }
        return menus;
    }

    // 3. 시간대별 (0~23시 24칸, 주문이 없는 시간은 0)
    public List<SalesHourDto> getHours(Long ownerId, Long storeId, LocalDate from, LocalDate to) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        Period period = toPeriod(from, to);
        return toHours(orderRepository.sumSalesByHour(storeId, SALES_STATUS, period.startAt(), period.endAt()));
    }

    // 하루 합계 지도를 단위(일·주·월) 칸으로 묶는다. 조회 기간의 모든 칸을 날짜 순으로 만들고, 매출이 없는 칸은 0
    // - day: 하루가 한 칸
    // - week: 월요일~일요일이 한 칸 (기간 처음·끝에서는 잘린 주)
    // - month: 1일~말일이 한 칸 (기간 처음·끝에서는 잘린 달)
    private List<SalesPeriodRowDto> toRows(String unit, Period period, Map<LocalDate, DailySales> daily) {
        List<SalesPeriodRowDto> rows = new ArrayList<>();
        LocalDate cursor = period.from();
        while(!cursor.isAfter(period.to())){
            // 이 칸의 마지막 날: 단위의 끝과 조회 종료일 중 이른 날
            LocalDate bucketEnd = switch (unit) {
                case "week" -> cursor.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                case "month" -> cursor.with(TemporalAdjusters.lastDayOfMonth());
                default -> cursor;
            };
            if (bucketEnd.isAfter(period.to())){
                bucketEnd = period.to();
            }
            // 칸 안의 날짜들을 하루씩 더한다.
            long orderCount = 0;
            long salesAmount = 0; 
            for(LocalDate day = cursor; !day.isAfter(bucketEnd); day = day.plusDays(1)) {
                DailySales sales = daily.get(day);
                if(sales !=null){
                    orderCount +=sales.orderCount();
                    salesAmount += sales.salesAmount();
                }
            }
            rows.add(SalesPeriodRowDto.builder()
                    .periodStart(cursor)
                    .periodEnd(bucketEnd)
                    .orderCount(orderCount)
                    .salesAmount(salesAmount)
                    .averageOrderAmount(average(salesAmount, orderCount))
                    .build());                
                cursor = bucketEnd.plusDays(1);
        }
        return rows;
    }

    // DB 결과([시, 주문 수, 매출])를 0~23시 24칸으로. 결과에 없는 시간은 0
    private List<SalesHourDto> toHours(List<Object[]> hourRows) {
        long[] counts = new long[24];
        long[] amounts = new long[24];
        for (Object[] row : hourRows){
            int hour =((Number) row[0]).intValue();
            counts[hour] = ((Number) row[1]).longValue();
            amounts[hour] = row[2] == null ?  0 : ((Number) row[2]).longValue();
        }
        List<SalesHourDto> hours = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            hours.add(SalesHourDto.builder().hour(hour).orderCount(counts[hour]).salesAmount(amounts[hour]).build());       
        } return hours;
    }

    // 객단가 = 매출 ÷ 주문 수 (원 단위 반올림). 주문이 없으면 0으로 나누지 않고 0
    private long average(long salesAmount, long orderCount) {
        return orderCount == 0 ? 0 : Math.round((double) salesAmount / orderCount);
    }

    // 기간 확인. 안 주면 오늘 포함 최근 30일. 시작이 끝보다 늦거나 366일을 넘으면 400
    private Period toPeriod(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? today() : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_PERIOD_DAYS - 1) : from;
        if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= MAX_PERIOD_DAYS) {
            throw new BusinessException(OwnerErrorCode.SALES_INVALID_PERIOD);
        }
        return new Period(start, end);
    }

    // 단위 문자열 확인 (대소문자 무시)
    private String toUnit(String unit) {
        String value = unit == null ? "" : unit.trim().toLowerCase();
        if (!value.equals("day") && !value.equals("week") && !value.equals("month")) {
            throw new BusinessException(OwnerErrorCode.SALES_INVALID_UNIT);
        }
        return value;
    }

    // DB 가 돌려준 날짜 값 → LocalDate (드라이버에 따라 LocalDate 또는 java.sql.Date 로 옴)
    private LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        return ((java.sql.Date) value).toLocalDate();
    }

    // 오늘 날짜 (DB 접속 시간대와 같은 한국 시간 기준)
    LocalDate today() {
        return LocalDate.now(KST);
    }
}
