package com.main2.delivery.owner.service.sales;

import com.main2.delivery.owner.dto.order.OwnerOrderTodaySummaryDto;
import com.main2.delivery.owner.dto.sales.SalesHourDto;
import com.main2.delivery.owner.dto.sales.SalesMenuDto;
import com.main2.delivery.owner.dto.sales.SalesPeriodRowDto;
import com.main2.delivery.owner.dto.sales.SalesReportDto;
import com.main2.delivery.owner.service.order.OwnerOrderHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// 매출 리포트·오늘 요약이 "SQL 로 직접 계산한 값"과 같은지 (DUDU-94 완료 기준, DUDU-87 기준 확인)
// 진짜 DB(도커 MySQL·Redis) 필요. 읽기만 하고 데이터를 바꾸지 않음. CI에서는 건너뜀
// 시드에서 점주가 연결된 가게 중 배달 완료 주문이 가장 많은 가게를 골라, 그 가게 주문이 있는 기간으로 확인
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class OwnerSalesReportDbTest {

    @Autowired OwnerSalesReportService ownerSalesReportService;
    @Autowired OwnerOrderHistoryService ownerOrderHistoryService;
    @Autowired JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long ownerId;
    private LocalDate from;
    private LocalDate to;

    @BeforeEach
    void pickStore() {
        Map<String, Object> store = jdbcTemplate.queryForMap(
                "select o.store_id as sid, s.owner_id as oid, date(max(o.created_at)) as last_day from orders o"
                        + " join store s on s.store_id = o.store_id"
                        + " where o.status = 'DELIVERED' and s.owner_id is not null group by o.store_id, s.owner_id order by count(*) desc limit 1");
        storeId = ((Number) store.get("sid")).longValue();
        ownerId = ((Number) store.get("oid")).longValue();
        to = ((java.sql.Date) store.get("last_day")).toLocalDate();
        from = to.minusMonths(3).plusDays(1);   // 마지막 주문일까지 3개월
    }

    @Test
    @DisplayName("3개월 월별 매출: 합계·월별 값이 SQL 로 직접 계산한 값과 같고, 응답 시간을 기록한다")
    void reportMatchesSql() {
        long startedAt = System.nanoTime();
        SalesReportDto report = ownerSalesReportService.getReport(ownerId, storeId, "month", from, to);
        long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000;

        Map<String, Object> total = jdbcTemplate.queryForMap(
                "select count(*) as cnt, coalesce(sum(menu_amount), 0) as amount from orders"
                        + " where store_id = ? and status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') and created_at >= ? and created_at < ?",
                storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        assertThat(report.getTotalOrderCount()).isEqualTo(((Number) total.get("cnt")).longValue());
        assertThat(report.getTotalSalesAmount()).isEqualTo(((Number) total.get("amount")).longValue());

        // 월별 칸 하나하나도 SQL 과 비교
        for (SalesPeriodRowDto row : report.getRows()) {
            Long amount = jdbcTemplate.queryForObject(
                    "select coalesce(sum(menu_amount), 0) from orders"
                            + " where store_id = ? and status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') and created_at >= ? and created_at < ?",
                    Long.class, storeId, row.getPeriodStart().atStartOfDay(), row.getPeriodEnd().plusDays(1).atStartOfDay());
            assertThat(row.getSalesAmount()).isEqualTo(amount);
        }
        System.out.printf("[DUDU-94] store=%d %s~%s 월별 리포트: 주문 %d건, 매출 %d원, %d칸, 응답 %dms%n",
                storeId, from, to, report.getTotalOrderCount(), report.getTotalSalesAmount(), report.getRows().size(), elapsedMs);
    }

    @Test
    @DisplayName("일·주·월 어느 단위로 묶어도 합계는 같다")
    void unitsAgree() {
        SalesReportDto day = ownerSalesReportService.getReport(ownerId, storeId, "day", from, to);
        SalesReportDto week = ownerSalesReportService.getReport(ownerId, storeId, "week", from, to);
        SalesReportDto month = ownerSalesReportService.getReport(ownerId, storeId, "month", from, to);

        assertThat(week.getTotalSalesAmount()).isEqualTo(day.getTotalSalesAmount());
        assertThat(month.getTotalSalesAmount()).isEqualTo(day.getTotalSalesAmount());
        assertThat(week.getTotalOrderCount()).isEqualTo(day.getTotalOrderCount());
        assertThat(month.getTotalOrderCount()).isEqualTo(day.getTotalOrderCount());
    }

    @Test
    @DisplayName("메뉴별 판매량 1위와 시간대별 합계가 SQL 과 같다")
    void menusAndHoursMatchSql() {
        List<SalesMenuDto> menus = ownerSalesReportService.getMenus(ownerId, storeId, from, to, 5);
        List<SalesHourDto> hours = ownerSalesReportService.getHours(ownerId, storeId, from, to);

        Map<String, Object> top = jdbcTemplate.queryForMap(
                "select sum(i.quantity) as qty from order_item i join orders o on o.order_id = i.order_id"
                        + " where o.store_id = ? and o.status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') and o.created_at >= ? and o.created_at < ?"
                        + " group by i.menu_name order by sum(i.quantity) desc limit 1",
                storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        assertThat(menus).isNotEmpty();
        assertThat(menus.get(0).getQuantity()).isEqualTo(((Number) top.get("qty")).longValue());

        Long total = jdbcTemplate.queryForObject(
                "select coalesce(sum(menu_amount), 0) from orders"
                        + " where store_id = ? and status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') and created_at >= ? and created_at < ?",
                Long.class, storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        assertThat(hours).hasSize(24);
        assertThat(hours.stream().mapToLong(SalesHourDto::getSalesAmount).sum()).isEqualTo(total);
    }

    @Test
    @DisplayName("오늘 요약: 쿼리가 실제 DB 에서 돌고, 매출·주문 수가 SQL 과 같다")
    void todaySummaryMatchesSql() {
        OwnerOrderTodaySummaryDto summary = ownerOrderHistoryService.getTodaySummary(ownerId, storeId);

        LocalDate today = summary.getDate();
        Long sales = jdbcTemplate.queryForObject(
                "select coalesce(sum(menu_amount), 0) from orders"
                        + " where store_id = ? and status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') and created_at >= ? and created_at < ?",
                Long.class, storeId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from orders where store_id = ? and status in ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED')"
                        + " and created_at >= ? and created_at < ?",
                Long.class, storeId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        assertThat(summary.getSalesAmount()).isEqualTo(sales);
        assertThat(summary.getOrderCount()).isEqualTo(count);
        assertThat(summary.getSettlement()).isNotNull();

        // 오늘 요약과 매출 리포트의 오늘 주문 수·매출·예상 입금액이 같아야 한다
        SalesReportDto report = ownerSalesReportService.getReport(ownerId, storeId, "day", today, today);
        assertThat(report.getTotalOrderCount()).isEqualTo(summary.getOrderCount());
        assertThat(summary.getHourly().stream().mapToLong(hour -> hour.getCount()).sum()).isEqualTo(summary.getOrderCount());
        assertThat(report.getTotalSalesAmount()).isEqualTo(summary.getSalesAmount());
        assertThat(report.getSettlement().getExpectedPayout()).isEqualTo(summary.getSettlement().getExpectedPayout());
    }
}
