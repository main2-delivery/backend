package com.main2.delivery.core.geo;

import java.util.ArrayList;
import java.util.List;

// Geohash 직접 구현 (DUDU-38)
// 좌표를 지도 격자 칸 이름(문자열)으로 바꾼다. 글자가 많을수록 칸이 작다
public class GeoHash {

    // 5비트(0~31)를 글자 하나로 바꿀 때 쓰는 표. a, i, l, o는 헷갈려서 뺌
    private static final String BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";

    // 가게에 저장할 글자 수. 6글자 = 위도 37도에서 약 1.0km x 0.6km 칸
    public static final int STORE_PRECISION = 6;

    // 계산만 하는 클래스라 객체 생성 막음
    private GeoHash() {
    }

    // 좌표 -> 칸 이름. 경도, 위도 범위를 번갈아 반으로 줄이며 1/0을 기록한다
    public static String encode(double lat, double lng, int precision) {
        double minLat = -90.0;
        double maxLat = 90.0;
        double minLng = -180.0;
        double maxLng = 180.0;

        StringBuilder hash = new StringBuilder();
        boolean isLng = true;   // 첫 번째는 경도 차례
        int bits = 0;           // 지금까지 기록한 비트를 숫자로 모은 값
        int bitCount = 0;       // 모은 비트 개수 (5개가 되면 글자 하나)

        while (hash.length() < precision) {
            if (isLng) {
                double mid = (minLng + maxLng) / 2;
                if (lng >= mid) {
                    bits = bits * 2 + 1;   // 동쪽 반 -> 1 기록
                    minLng = mid;          // 동쪽 반만 남김
                } else {
                    bits = bits * 2;       // 서쪽 반 -> 0 기록
                    maxLng = mid;          // 서쪽 반만 남김
                }
            } else {
                double mid = (minLat + maxLat) / 2;
                if (lat >= mid) {
                    bits = bits * 2 + 1;   // 북쪽 반 -> 1 기록
                    minLat = mid;          // 북쪽 반만 남김
                } else {
                    bits = bits * 2;       // 남쪽 반 -> 0 기록
                    maxLat = mid;          // 남쪽 반만 남김
                }
            }
            isLng = !isLng;   // 경도 <-> 위도 차례 바꾸기
            bitCount++;

            if (bitCount == 5) {
                hash.append(BASE32.charAt(bits));   // 5비트 숫자(0~31)를 글자로
                bits = 0;
                bitCount = 0;
            }
        }
        return hash.toString();
    }

    // 칸 하나의 세로 길이(위도 도). 전체 비트 중 위도 몫은 절반(내림)
    public static double cellHeight(int precision) {
        int latBits = precision * 5 / 2;
        return 180.0 / Math.pow(2, latBits);
    }

    // 칸 하나의 가로 길이(경도 도). 전체 비트 중 나머지가 경도 몫
    public static double cellWidth(int precision) {
        int lngBits = precision * 5 - precision * 5 / 2;
        return 360.0 / Math.pow(2, lngBits);
    }

    // 직사각형(검색 범위)을 빈틈없이 덮는 칸 이름 목록
    // 칸 크기만큼씩 점을 찍어 각 점의 칸 이름을 모은다. 마지막 줄은 범위 끝에 맞춘다
    public static List<String> cellsCovering(double minLat, double maxLat,
                                             double minLng, double maxLng, int precision) {
        double height = cellHeight(precision);
        double width = cellWidth(precision);
        List<String> cells = new ArrayList<>();

        double lat = minLat;
        while (true) {
            double lng = minLng;
            while (true) {
                String cell = encode(lat, lng, precision);
                if (!cells.contains(cell)) {   // 같은 칸 중복 제거
                    cells.add(cell);
                }
                if (lng >= maxLng) {
                    break;
                }
                lng = Math.min(lng + width, maxLng);   // 오른쪽 끝을 넘지 않게
            }
            if (lat >= maxLat) {
                break;
            }
            lat = Math.min(lat + height, maxLat);      // 위쪽 끝을 넘지 않게
        }
        return cells;
    }
}