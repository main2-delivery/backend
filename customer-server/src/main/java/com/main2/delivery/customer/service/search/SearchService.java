package com.main2.delivery.customer.service.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.core.geo.GeoHash;
import com.main2.delivery.customer.dto.search.SearchResponse;
import com.main2.delivery.customer.dto.search.SearchStoreResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.review.StoreRatingSummary;
import com.main2.delivery.customer.repository.store.MenuNameRow;
import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;
import com.main2.delivery.customer.util.DistanceUtils;
import com.main2.delivery.customer.util.HangulUtils;

import lombok.RequiredArgsConstructor;

// 가게·메뉴 검색 (DUDU-40)
// 배달 가능한 가게(DUDU-38과 같은 판단) 안에서 가게 이름·메뉴 이름을 찾음
// 일반 검색 → 결과가 없으면 자모 단위 편집거리로 오타 보정 후 다시 검색. 자음만 입력하면 초성 검색
@Service
@RequiredArgsConstructor
public class SearchService {

    private static final int DEFAULT_RADIUS_M = 3000;
    private static final int MAX_QUERY_LENGTH = 30;
    private static final int MAX_MATCHED_MENUS = 3;

    private final StoreRepository storeRepository;
    private final MenuRepository menuRepository;
    private final ReviewRepository reviewRepository;
    private final UserAddressRepository addressRepository;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;

    @Transactional(readOnly = true)
    public SearchResponse search(Long userId, String query, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0 이상, size는 1~50");
        }
        String q = HangulUtils.normalize(query);
        if (q.isEmpty() || q.length() > MAX_QUERY_LENGTH) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "검색어는 1~30자");
        }
        UserAddressEntity home = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,
                        "기본 배달 주소를 먼저 설정해 주세요"));

        // 1. 배달 가능 가게 (Geohash 칸 후보 → 직선거리 ≤ 가게 반경)
        List<StoreEntity> stores = new ArrayList<>();
        Map<Long, Integer> distanceById = new HashMap<>();
        findDeliverable(home.getLat().doubleValue(), home.getLng().doubleValue(), stores, distanceById);

        // 2. 그 가게들의 메뉴 이름 (쿼리 1번)
        Map<Long, List<String>> menusByStore = loadMenus(stores);

        // 3. 일치 찾기. 결과가 없으면 오타 보정 후 한 번 더
        boolean chosungOnly = HangulUtils.isChosungOnly(q);
        List<SearchStoreResponse> hits = match(stores, distanceById, menusByStore, q, chosungOnly);
        String corrected = null;
        if (hits.isEmpty() && !chosungOnly) {
            corrected = correct(stores, menusByStore, q);
            if (corrected != null) {
                hits = match(stores, distanceById, menusByStore, corrected, false);
            }
        }

        // 4. 정렬: 영업 종료는 아래, 가게 이름 일치가 메뉴 일치보다 위, 그다음 가까운 순
        hits.sort((a, b) -> {
            boolean aClosed = a.getStore().getStatus().equals("CLOSED");
            boolean bClosed = b.getStore().getStatus().equals("CLOSED");
            if (aClosed != bClosed) {
                return aClosed ? 1 : -1;
            }
            if (a.isNameMatched() != b.isNameMatched()) {
                return a.isNameMatched() ? -1 : 1;
            }
            return Integer.compare(a.getStore().getDistanceM(), b.getStore().getDistanceM());
        });

        // 5. 페이지만큼 잘라서 평점·동적 배달팁 채우기
        List<SearchStoreResponse> pageHits = new ArrayList<>();
        int from = page * size;
        int to = Math.min(from + size, hits.size());
        for (int i = from; i < to; i++) {
            pageHits.add(hits.get(i));
        }
        fillPage(pageHits, stores);
        return new SearchResponse(query.trim(), corrected, hits.size(), pageHits);
    }

    // 가게 목록(StoreService)과 같은 판단: 최대 반경 사각형을 덮는 칸 → 직선거리 ≤ 가게 반경
    private void findDeliverable(double myLat, double myLng, List<StoreEntity> out, Map<Long, Integer> distanceById) {
        Integer maxRadius = storeRepository.findMaxDeliveryRadius();
        int range = maxRadius == null ? DEFAULT_RADIUS_M : maxRadius;
        double latRange = range / 111000.0;
        double lngRange = range / (111000.0 * Math.cos(Math.toRadians(myLat)));
        List<String> cells = GeoHash.cellsCovering(
                myLat - latRange, myLat + latRange, myLng - lngRange, myLng + lngRange, GeoHash.STORE_PRECISION);
        for (StoreEntity store : storeRepository.findInCells(cells, null)) {
            double distance = DistanceUtils.meters(myLat, myLng,
                    store.getLat().doubleValue(), store.getLng().doubleValue());
            if (distance <= store.getDeliveryRadiusM()) {
                out.add(store);
                distanceById.put(store.getId(), (int) Math.round(distance));
            }
        }
    }

    // 가게 ID → 메뉴 이름 목록
    private Map<Long, List<String>> loadMenus(List<StoreEntity> stores) {
        Map<Long, List<String>> menusByStore = new HashMap<>();
        if (stores.isEmpty()) {
            return menusByStore;
        }
        List<Long> storeIds = new ArrayList<>();
        for (StoreEntity store : stores) {
            storeIds.add(store.getId());
        }
        for (MenuNameRow row : menuRepository.findSearchMenus(storeIds)) {
            List<String> menus = menusByStore.get(row.getStoreId());
            if (menus == null) {
                menus = new ArrayList<>();
                menusByStore.put(row.getStoreId(), menus);
            }
            menus.add(row.getMenuName());
        }
        return menusByStore;
    }

    // 가게 이름 또는 메뉴 이름에 검색어가 들어 있는 가게
    private List<SearchStoreResponse> match(List<StoreEntity> stores, Map<Long, Integer> distanceById,
                                            Map<Long, List<String>> menusByStore, String q, boolean chosungOnly) {
        List<SearchStoreResponse> hits = new ArrayList<>();
        for (StoreEntity store : stores) {
            boolean nameMatched = contains(store.getStoreName(), q, chosungOnly);
            List<String> matchedMenus = new ArrayList<>();
            List<String> menus = menusByStore.get(store.getId());
            if (menus != null) {
                for (String menu : menus) {
                    if (matchedMenus.size() >= MAX_MATCHED_MENUS) {
                        break;
                    }
                    if (contains(menu, q, chosungOnly) && !matchedMenus.contains(menu)) {
                        matchedMenus.add(menu);
                    }
                }
            }
            if (nameMatched || !matchedMenus.isEmpty()) {
                StoreListResponse item = new StoreListResponse(store, distanceById.get(store.getId()));
                hits.add(new SearchStoreResponse(item, matchedMenus, nameMatched));
            }
        }
        return hits;
    }

    // 공백 빼고 비교. 자음만 입력했으면 초성끼리 비교
    private boolean contains(String text, String q, boolean chosungOnly) {
        String normalized = HangulUtils.normalize(text);
        if (chosungOnly) {
            return HangulUtils.chosung(normalized).contains(q);
        }
        return normalized.contains(q);
    }

    // 오타 보정: 가게·메뉴 이름에서 검색어와 글자 수가 비슷한(±1) 부분을 잘라 자모 편집거리가 가장 작은 것
    // 허용 거리 안에 없으면 null (엉뚱한 보정 방지)
    private String correct(List<StoreEntity> stores, Map<Long, List<String>> menusByStore, String q) {
        String qJamo = HangulUtils.decompose(q);
        int allowed = allowedDistance(qJamo.length());
        if (allowed == 0) {
            return null;
        }
        List<String> texts = new ArrayList<>();
        for (StoreEntity store : stores) {
            texts.add(store.getStoreName());
            List<String> menus = menusByStore.get(store.getId());
            if (menus != null) {
                texts.addAll(menus);
            }
        }

        String best = null;
        int bestDistance = allowed + 1;
        for (String text : texts) {
            String t = HangulUtils.normalize(text);
            for (int len = Math.max(1, q.length() - 1); len <= q.length() + 1; len++) {
                for (int start = 0; start + len <= t.length(); start++) {
                    String part = t.substring(start, start + len);
                    int distance = HangulUtils.editDistance(HangulUtils.decompose(part), qJamo);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = part;
                    }
                }
            }
        }
        return best;
    }

    // 허용 거리: 자모 3개 이하(예: "피")는 보정 안 함, 4~8개는 1, 9개 이상은 2
    private int allowedDistance(int jamoLength) {
        if (jamoLength < 4) {
            return 0;
        }
        if (jamoLength <= 8) {
            return 1;
        }
        return 2;
    }

    // 이번 페이지 가게들만 평점·리뷰 수와 동적 배달팁을 채움 (쿼리 수는 가게 수와 상관없이 고정)
    private void fillPage(List<SearchStoreResponse> pageHits, List<StoreEntity> stores) {
        if (pageHits.isEmpty()) {
            return;
        }
        Map<Long, StoreEntity> storeById = new HashMap<>();
        for (StoreEntity store : stores) {
            storeById.put(store.getId(), store);
        }
        List<Long> storeIds = new ArrayList<>();
        List<StoreEntity> pageStores = new ArrayList<>();
        for (SearchStoreResponse hit : pageHits) {
            storeIds.add(hit.getStore().getStoreId());
            pageStores.add(storeById.get(hit.getStore().getStoreId()));
        }
        Map<Long, StoreRatingSummary> ratingMap = new HashMap<>();
        for (StoreRatingSummary summary : reviewRepository.findRatingSummaries(storeIds)) {
            ratingMap.put(summary.getStoreId(), summary);
        }
        Map<Long, DeliveryFeeQuote> quotes = dynamicDeliveryFeeService.quoteAll(pageStores);
        for (SearchStoreResponse hit : pageHits) {
            StoreListResponse item = hit.getStore();
            StoreRatingSummary summary = ratingMap.get(item.getStoreId());
            if (summary != null) {
                item.setRatingAvg(round1(summary.getRatingAvg()));
                item.setReviewCount(summary.getReviewCount());
            }
            item.applyDeliveryFee(quotes.get(item.getStoreId()));
        }
    }

    private double round1(Double avg) {
        if (avg == null) {
            return 0.0;
        }
        return Math.round(avg * 10) / 10.0;
    }
}