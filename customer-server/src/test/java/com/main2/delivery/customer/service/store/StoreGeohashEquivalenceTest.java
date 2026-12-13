package com.main2.delivery.customer.service.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.geo.GeoHash;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.util.DistanceUtils;

// Geohash 칸 방식이 옛 사각형 방식과 결과가 같은지, DB가 읽는 행이 얼마나 줄었는지 (DUDU-38)
// 진짜 DB(도커, 가게 약 1만 1천 개)로 돌림. CI에는 MySQL이 없어서 건너뜀 (로컬에서만 실행)
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class StoreGeohashEquivalenceTest {

    static final int POINTS = 100;   // 고객 위치 100곳으로 비교

    @Autowired StoreRepository storeRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("직접 만든 GeoHash.encode 값이 MySQL 내장 ST_GeoHash 와 모든 가게에서 같다")
    void encodeMatchesMysql() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select store_id, lat, lng, cast(ST_GeoHash(lng, lat, 6) as char) as mysql_hash from store");
        int mismatch = 0;
        for (Map<String, Object> row : rows) {
            double lat = ((Number) row.get("lat")).doubleValue();
            double lng = ((Number) row.get("lng")).doubleValue();
            String mine = GeoHash.encode(lat, lng, GeoHash.STORE_PRECISION);
            if (!mine.equals(row.get("mysql_hash"))) {
                mismatch++;
                System.out.println("다름: store " + row.get("store_id") + " 직접=" + mine + " MySQL=" + row.get("mysql_hash"));
            }
        }
        System.out.println("[38] 가게 " + rows.size() + "개 중 직접 구현과 MySQL 값이 다른 가게: " + mismatch);
        assertThat(rows).isNotEmpty();
        assertThat(mismatch).isZero();
    }

    @Test
    @DisplayName("고객 위치 100곳에서 칸 방식(새)과 사각형 방식(옛)의 배달 가능 가게가 똑같다")
    void sameResultAsBox() {
        int range = searchRange();
        List<Map<String, Object>> points = randomPoints();
        long boxCandidates = 0;
        long cellCandidates = 0;
        for (Map<String, Object> p : points) {
            double lat = ((Number) p.get("lat")).doubleValue();
            double lng = ((Number) p.get("lng")).doubleValue();
            double latRange = range / 111000.0;
            double lngRange = range / (111000.0 * Math.cos(Math.toRadians(lat)));

            List<StoreEntity> box = storeRepository.findInBox(
                    lat - latRange, lat + latRange, lng - lngRange, lng + lngRange, null);
            List<String> cells = GeoHash.cellsCovering(
                    lat - latRange, lat + latRange, lng - lngRange, lng + lngRange, GeoHash.STORE_PRECISION);
            List<StoreEntity> inCells = storeRepository.findInCells(cells, null);

            boxCandidates += box.size();
            cellCandidates += inCells.size();
            assertThat(deliverable(inCells, lat, lng)).isEqualTo(deliverable(box, lat, lng));
        }
        // 칸은 사각형을 넉넉하게 덮어서 후보가 조금 더 많은 게 정상 (최종 결과는 위에서 같음을 확인)
        System.out.println("[38] 후보 수 합계 - 사각형: " + boxCandidates + ", 칸: " + cellCandidates);
    }

    @Test
    @DisplayName("같은 위치 100곳에서 DB가 읽은 행 수(Handler_read) 비교: 칸 방식이 더 적다")
    void rowsReadComparison() {
        int range = searchRange();
        List<Map<String, Object>> points = randomPoints();
        long[] totals = jdbcTemplate.execute((ConnectionCallback<long[]>) con -> {
            long boxRows = 0;
            long cellRows = 0;
            for (Map<String, Object> p : points) {
                double lat = ((Number) p.get("lat")).doubleValue();
                double lng = ((Number) p.get("lng")).doubleValue();
                double latRange = range / 111000.0;
                double lngRange = range / (111000.0 * Math.cos(Math.toRadians(lat)));

                long before = handlerReads(con);
                try (PreparedStatement ps = con.prepareStatement(
                        "select store_id from store where lat between ? and ? and lng between ? and ?")) {
                    ps.setDouble(1, lat - latRange);
                    ps.setDouble(2, lat + latRange);
                    ps.setDouble(3, lng - lngRange);
                    ps.setDouble(4, lng + lngRange);
                    drain(ps);
                }
                boxRows += handlerReads(con) - before;

                List<String> cells = GeoHash.cellsCovering(
                        lat - latRange, lat + latRange, lng - lngRange, lng + lngRange, GeoHash.STORE_PRECISION);
                String marks = String.join(",", Collections.nCopies(cells.size(), "?"));
                before = handlerReads(con);
                try (PreparedStatement ps = con.prepareStatement(
                        "select store_id from store where geohash in (" + marks + ")")) {
                    for (int i = 0; i < cells.size(); i++) {
                        ps.setString(i + 1, cells.get(i));
                    }
                    drain(ps);
                }
                cellRows += handlerReads(con) - before;
            }
            return new long[] { boxRows, cellRows };
        });
        System.out.println("[38] 위치 " + points.size() + "곳 DB 읽은 행 합계 - 사각형(lat,lng 인덱스): "
                + totals[0] + ", Geohash 칸: " + totals[1]);
        assertThat(totals[1]).isLessThan(totals[0]);
    }

    // 가장 큰 배달 반경 (없으면 3km)
    private int searchRange() {
        Integer maxRadius = storeRepository.findMaxDeliveryRadius();
        if (maxRadius == null) {
            return 3000;
        }
        return maxRadius;
    }

    // 가게 좌표 중 100곳을 고객 위치로 씀 (rand(38): 매번 같은 100곳)
    private List<Map<String, Object>> randomPoints() {
        return jdbcTemplate.queryForList("select lat, lng from store order by rand(38) limit " + POINTS);
    }

    // 직선거리 <= 가게 배달 반경 인 가게 ID 모음 (서비스와 같은 판정)
    private Set<Long> deliverable(List<StoreEntity> stores, double lat, double lng) {
        Set<Long> ids = new TreeSet<>();
        for (StoreEntity store : stores) {
            double distance = DistanceUtils.meters(lat, lng,
                    store.getLat().doubleValue(), store.getLng().doubleValue());
            if (distance <= store.getDeliveryRadiusM()) {
                ids.add(store.getId());
            }
        }
        return ids;
    }

    // 이 연결(세션)에서 지금까지 읽은 행 수 합계 (Handler_read_* 전부 더함)
    private long handlerReads(Connection con) throws SQLException {
        long sum = 0;
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("show session status like 'Handler_read%'")) {
            while (rs.next()) {
                sum += rs.getLong(2);
            }
        }
        return sum;
    }

    // 결과를 끝까지 읽어야 DB가 실제로 다 읽음
    private void drain(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rs.getLong(1);
            }
        }
    }
}