package com.main2.delivery.core.geo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GeoHashTest {

    @Test
    @DisplayName("공식 예제 좌표는 알려진 geohash와 같다")
    void encodeKnownExample() {
        // 위키백과 Geohash 문서의 예제 값
        assertEquals("u4pruydqqvj", GeoHash.encode(57.64911, 10.40744, 11));
    }

    @Test
    @DisplayName("서울시청과 테스트 고객 위치의 6글자 칸 이름")
    void encodeSeoul() {
        assertEquals("wydm9q", GeoHash.encode(37.5665, 126.9780, 6));
        assertEquals("wydkbb", GeoHash.encode(37.3981923, 126.9494372, 6));
    }

    @Test
    @DisplayName("짧은 칸 이름은 긴 칸 이름의 앞부분이다")
    void prefixProperty() {
        String six = GeoHash.encode(37.5665, 126.9780, 6);
        String five = GeoHash.encode(37.5665, 126.9780, 5);
        assertTrue(six.startsWith(five));   // 큰 칸 안에 작은 칸이 들어 있음
    }

    @Test
    @DisplayName("6글자 칸 크기는 세로 약 0.0055도, 가로 약 0.011도")
    void cellSize() {
        assertEquals(0.0054932, GeoHash.cellHeight(6), 0.0000001);
        assertEquals(0.0109863, GeoHash.cellWidth(6), 0.0000001);
    }

    @Test
    @DisplayName("직사각형 안 어느 점이든 그 점의 칸이 목록에 들어 있다 (빈틈 없음)")
    void coveringHasNoGap() {
        double minLat = 37.371;
        double maxLat = 37.425;
        double minLng = 126.915;
        double maxLng = 126.983;
        List<String> cells = GeoHash.cellsCovering(minLat, maxLat, minLng, maxLng, 6);

        // 범위를 200등분해서 201 x 201개 점을 모두 검사
        for (int i = 0; i <= 200; i++) {
            for (int j = 0; j <= 200; j++) {
                double lat = minLat + (maxLat - minLat) * i / 200;
                double lng = minLng + (maxLng - minLng) * j / 200;
                String cell = GeoHash.encode(lat, lng, 6);
                assertTrue(cells.contains(cell), "빠진 칸: " + cell);
            }
        }
    }
}