package com.main2.delivery.common.geocode;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// 카카오 로컬 API 로 주소를 위경도로 바꾸고, 주소·장소를 검색한다 (키가 없으면 변환하지 않고 빈 값)
@Slf4j
@Service
public class GeoCodingService {

    private static final String KAKAO_LOCAL_URL = "https://dapi.kakao.com";
    // 주소 검색(address.json)에서 가져올 개수
    private static final int ADDRESS_SIZE = 5;
    // 장소 검색(keyword.json)에서 가져올 개수 (카카오는 최대 15)
    private static final int KEYWORD_SIZE = 15;
    // 앱에 돌려줄 최대 개수
    private static final int MAX_RESULT = 15;

    private final String apiKey;
    private final RestClient restClient;

    public GeoCodingService(@Value("${kakao.rest-api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = RestClient.builder().baseUrl(KAKAO_LOCAL_URL).build();
    }

    public Optional<GeoPoint> geocode(String address) {
        if (apiKey.isBlank()) {
            log.warn("kakao.rest-api-key 가 비어 있어 주소를 좌표로 바꾸지 못했어요");
            return Optional.empty();
        }
        if (address == null || address.isBlank()) {
            return Optional.empty();
        }
        try {
            KakaoAddressResponse response = restClient.get()
                    .uri(uri -> uri.path("/v2/local/search/address.json").queryParam("query", address.trim()).build())
                    .header("Authorization", "KakaoAK " + apiKey)
                    .retrieve()
                    .body(KakaoAddressResponse.class);
            if (response == null || response.getDocuments().isEmpty()) {
                return Optional.empty();
            }
            KakaoAddressResponse.Document first = response.getDocuments().get(0);
            BigDecimal lat = new BigDecimal(first.getY()).setScale(7, RoundingMode.HALF_UP);
            BigDecimal lng = new BigDecimal(first.getX()).setScale(7, RoundingMode.HALF_UP);
            return Optional.of(new GeoPoint(lat, lng));
        } catch (RestClientException | NumberFormatException e) {
            log.warn("주소 좌표 변환 실패: {}", e.getMessage());
            return Optional.empty();
        }
    }

    // 검색어로 후보 목록을 찾는다 (주소 검색 + 장소 검색을 합침, 최대 MAX_RESULT개)
    // - "월드컵북로 21" 같은 정확한 주소 → 주소 검색에서 나옴
    // - "관악구", "서울대" 같은 일부 검색어 → 장소 검색에서 여러 건 나옴
    // 키가 없거나 호출에 실패하면 빈 목록 (원인은 서버 로그에 남김)
    public List<AddressCandidate> searchAddresses(String keyword) {
        if (apiKey.isBlank()) {
            log.warn("kakao.rest-api-key 가 비어 있어 주소를 검색하지 못했어요");
            return List.of();
        }
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        String text = keyword.trim();

        List<AddressCandidate> result = new ArrayList<>();
        // 같은 결과가 두 번 나오지 않게 "도로명주소|이름" 을 적어 두는 곳
        Set<String> seen = new HashSet<>();

        // 1) 주소 검색 결과를 먼저 담음 (정확한 주소를 쳤을 때 맨 위에 나오도록)
        for (AddressCandidate candidate : searchByAddress(text)) {
            addIfNew(result, seen, candidate);
        }
        // 2) 장소 검색 결과를 이어서 담음
        for (AddressCandidate candidate : searchByKeyword(text)) {
            addIfNew(result, seen, candidate);
        }
        return result;
    }

    // 좌표로 주소를 찾는다 (현재 위치로 찾기) - 주소를 못 찾으면 빈 값
    public Optional<AddressCandidate> reverseGeocode(BigDecimal lat, BigDecimal lng) {
        if (apiKey.isBlank()) {
            log.warn("kakao.rest-api-key 가 비어 있어 좌표를 주소로 바꾸지 못했어요");
            return Optional.empty();
        }
        if (lat == null || lng == null) {
            return Optional.empty();
        }
        try {
            // 카카오는 x = 경도, y = 위도 순서
            KakaoCoordResponse response = restClient.get()
                    .uri(uri -> uri.path("/v2/local/geo/coord2address.json")
                            .queryParam("x", lng.toPlainString())
                            .queryParam("y", lat.toPlainString())
                            .build())
                    .header("Authorization", "KakaoAK " + apiKey)
                    .retrieve()
                    .body(KakaoCoordResponse.class);
            if (response == null || response.getDocuments().isEmpty()) {
                return Optional.empty();
            }
            KakaoCoordResponse.Document document = response.getDocuments().get(0);

            String jibun = "";
            if (document.getAddress() != null && document.getAddress().getAddressName() != null) {
                jibun = document.getAddress().getAddressName();
            }
            String road = "";
            String building = "";
            String zip = "";
            KakaoAddressResponse.RoadAddress roadAddress = document.getRoadAddress();
            if (roadAddress != null) {
                road = roadAddress.getAddressName() == null ? "" : roadAddress.getAddressName();
                building = roadAddress.getBuildingName() == null ? "" : roadAddress.getBuildingName();
                zip = roadAddress.getZoneNo() == null ? "" : roadAddress.getZoneNo();
            }
            // 도로명 주소가 없는 곳은 지번 주소를 대신 씀
            if (road.isBlank()) {
                road = jibun;
            }
            if (road.isBlank()) {
                return Optional.empty();
            }
            // 좌표는 앱이 보낸 현재 위치 그대로 돌려줌
            return Optional.of(new AddressCandidate(road, building, zip, jibun,
                    lat.setScale(7, RoundingMode.HALF_UP), lng.setScale(7, RoundingMode.HALF_UP)));
        } catch (RestClientException e) {
            log.warn("좌표 주소 변환 실패: {}", e.getMessage());
            return Optional.empty();
        }
    }

    // 카카오 주소 검색 (완성된 주소용). "지역(REGION)" 결과는 뺌
    private List<AddressCandidate> searchByAddress(String text) {
        List<AddressCandidate> list = new ArrayList<>();
        try {
            KakaoAddressResponse response = restClient.get()
                    .uri(uri -> uri.path("/v2/local/search/address.json")
                            .queryParam("query", text)
                            .queryParam("size", ADDRESS_SIZE)
                            .build())
                    .header("Authorization", "KakaoAK " + apiKey)
                    .retrieve()
                    .body(KakaoAddressResponse.class);
            if (response == null) {
                return list;
            }
            for (KakaoAddressResponse.Document document : response.getDocuments()) {
                // "관악구" 같은 지역 이름 결과는 배달 주소로 쓸 수 없어서 제외
                if ("REGION".equals(document.getAddressType())) {
                    continue;
                }
                list.add(toCandidate(document));
            }
        } catch (RestClientException | NumberFormatException e) {
            log.warn("주소 검색 실패: {}", e.getMessage());
        }
        return list;
    }

    // 카카오 장소 검색 (건물·학교·가게 이름이나 일부 단어용)
    private List<AddressCandidate> searchByKeyword(String text) {
        List<AddressCandidate> list = new ArrayList<>();
        try {
            KakaoKeywordResponse response = restClient.get()
                    .uri(uri -> uri.path("/v2/local/search/keyword.json")
                            .queryParam("query", text)
                            .queryParam("size", KEYWORD_SIZE)
                            .build())
                    .header("Authorization", "KakaoAK " + apiKey)
                    .retrieve()
                    .body(KakaoKeywordResponse.class);
            if (response == null) {
                return list;
            }
            for (KakaoKeywordResponse.Document document : response.getDocuments()) {
                String jibun = document.getAddressName() == null ? "" : document.getAddressName();
                String road = document.getRoadAddressName() == null ? "" : document.getRoadAddressName();
                // 도로명 주소가 없는 장소는 지번 주소를 대신 씀
                if (road.isBlank()) {
                    road = jibun;
                }
                String name = document.getPlaceName() == null ? "" : document.getPlaceName();
                // 장소 검색 결과에는 우편번호가 없어서 빈 문자열
                list.add(new AddressCandidate(road, name, "", jibun,
                        toDecimal(document.getY()), toDecimal(document.getX())));
            }
        } catch (RestClientException | NumberFormatException e) {
            log.warn("장소 검색 실패: {}", e.getMessage());
        }
        return list;
    }

    // 처음 보는 결과만 목록에 담음 (최대 MAX_RESULT개까지)
    private void addIfNew(List<AddressCandidate> result, Set<String> seen, AddressCandidate candidate) {
        if (result.size() >= MAX_RESULT) {
            return;
        }
        String key = candidate.getRoadAddress() + "|" + candidate.getBuildingName();
        if (seen.add(key)) {
            result.add(candidate);
        }
    }

    // 카카오 주소 검색 응답 한 건을 후보 한 건으로 바꾼다 (없는 값은 빈 문자열)
    private AddressCandidate toCandidate(KakaoAddressResponse.Document document) {
        String jibun = "";
        if (document.getAddress() != null && document.getAddress().getAddressName() != null) {
            jibun = document.getAddress().getAddressName();
        }
        String road = "";
        String building = "";
        String zip = "";
        KakaoAddressResponse.RoadAddress roadAddress = document.getRoadAddress();
        if (roadAddress != null) {
            road = roadAddress.getAddressName() == null ? "" : roadAddress.getAddressName();
            building = roadAddress.getBuildingName() == null ? "" : roadAddress.getBuildingName();
            zip = roadAddress.getZoneNo() == null ? "" : roadAddress.getZoneNo();
        }
        // 도로명 주소가 없는 결과는 도로명 자리에 지번 주소를 넣음 (앱이 주소 한 줄은 꼭 보여야 하므로)
        if (road.isBlank()) {
            road = jibun;
        }
        return new AddressCandidate(road, building, zip, jibun,
                toDecimal(document.getY()), toDecimal(document.getX()));
    }

    // 카카오가 문자열로 준 좌표를 소수점 7자리 숫자로 바꿈
    private BigDecimal toDecimal(String value) {
        return new BigDecimal(value).setScale(7, RoundingMode.HALF_UP);
    }
}