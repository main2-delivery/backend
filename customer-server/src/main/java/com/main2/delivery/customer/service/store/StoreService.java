package com.main2.delivery.customer.service.store;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.customer.dto.store.MenuResponse;
import com.main2.delivery.customer.dto.store.StoreDetailResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.review.StoreRatingSummary;
import com.main2.delivery.customer.repository.store.MenuBoardCacheRepository;
import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;
import com.main2.delivery.customer.util.DistanceUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StoreService {

    // 가게가 하나도 없어서 최대 반경을 못 구할 때 쓰는 기본 반경 (DB 기본값과 같은 3000m)
    private static final int DEFAULT_RADIUS_M = 3000;

    private final StoreRepository storeRepository;
    private final ReviewRepository reviewRepository;
    private final MenuRepository menuRepository;
    private final UserAddressRepository addressRepository;
    private final MenuBoardCacheRepository menuBoardCache;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;   // DUDU-62

    // [1] 배달 가능 가게 목록 (내 기본 주소 기준)
    @Transactional(readOnly = true)
    public List<StoreListResponse> findStores(Long userId, Long categoryId, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0 이상, size는 1~50");
        }
        UserAddressEntity home = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,
                        "기본 배달 주소를 먼저 설정해 주세요"));
        double myLat = home.getLat().doubleValue();
        double myLng = home.getLng().doubleValue();

        // 1. 위경도 사각형으로 후보를 좁힘
        //    사각형 크기 = 전체 가게 중 가장 큰 배달 반경
        //    (예전에는 5km 고정이라, 반경이 5km보다 큰 가게는 배달 가능한 거리여도 후보에서 빠졌음)
        Integer maxRadius = storeRepository.findMaxDeliveryRadius();
        int searchRangeM = DEFAULT_RADIUS_M;
        if (maxRadius != null) {
            searchRangeM = maxRadius;
        }
        // 위도 1도 ≈ 111km
        double latRange = searchRangeM / 111000.0;
        // 경도 1도의 길이는 위도가 높을수록 짧아져서 cos(위도)를 곱해 보정
        double lngRange = searchRangeM / (111000.0 * Math.cos(Math.toRadians(myLat)));
        List<StoreEntity> candidates = storeRepository.findInBox(
                myLat - latRange, myLat + latRange, myLng - lngRange, myLng + lngRange, categoryId);

        // 2. 실제 거리를 계산해서 가게 배달 반경 안만 남김
        List<StoreListResponse> inRange = new ArrayList<>();
        Map<Long, StoreEntity> storeById = new HashMap<>();   // 6번 동적 배달팁 계산용 (DUDU-62)
        for (StoreEntity store : candidates) {
            double distance = DistanceUtils.meters(myLat, myLng,
                    store.getLat().doubleValue(), store.getLng().doubleValue());
            if (distance <= store.getDeliveryRadiusM()) {
                storeById.put(store.getId(), store);
                inRange.add(new StoreListResponse(store, (int) Math.round(distance)));
            }
        }

        // 3. 정렬: 영업 종료(CLOSED)는 아래, 그다음 가까운 순
        inRange.sort((a, b) -> {
            boolean aClosed = a.getStatus().equals("CLOSED");
            boolean bClosed = b.getStatus().equals("CLOSED");
            if (aClosed && !bClosed) {
                return 1;
            }
            if (!aClosed && bClosed) {
                return -1;
            }
            return a.getDistanceM() - b.getDistanceM();
        });

        // 4. 요청한 페이지만큼 잘라냄
        List<StoreListResponse> result = new ArrayList<>();
        int from = page * size;
        int to = Math.min(from + size, inRange.size());
        for (int i = from; i < to; i++) {
            result.add(inRange.get(i));
        }

        if (!result.isEmpty()) {
            // 5. 이 페이지 가게들의 평점·리뷰 수를 한 번에 채움
            List<Long> storeIds = new ArrayList<>();
            for (StoreListResponse item : result) {
                storeIds.add(item.getStoreId());
            }
            Map<Long, StoreRatingSummary> ratingMap = new HashMap<>();
            for (StoreRatingSummary summary : reviewRepository.findRatingSummaries(storeIds)) {
                ratingMap.put(summary.getStoreId(), summary);
            }
            for (StoreListResponse item : result) {
                StoreRatingSummary summary = ratingMap.get(item.getStoreId());
                if (summary != null) {
                    item.setRatingAvg(round1(summary.getRatingAvg()));
                    item.setReviewCount(summary.getReviewCount());
                }
            }

            // 6. 이 페이지 가게들의 동적 배달팁을 한 번에 (가게 수와 상관없이 쿼리 2번, DUDU-62)
            List<StoreEntity> pageStores = new ArrayList<>();
            for (StoreListResponse item : result) {
                pageStores.add(storeById.get(item.getStoreId()));
            }
            Map<Long, DeliveryFeeQuote> quotes = dynamicDeliveryFeeService.quoteAll(pageStores);
            for (StoreListResponse item : result) {
                item.applyDeliveryFee(quotes.get(item.getStoreId()));
            }
        }
        return result;
    }

    // [2] 가게 상세
    @Transactional(readOnly = true)
    public StoreDetailResponse findStoreDetail(Long storeId) {
        StoreEntity store = findStore(storeId);

        List<Long> storeIds = new ArrayList<>();
        storeIds.add(storeId);
        List<StoreRatingSummary> summaries = reviewRepository.findRatingSummaries(storeIds);

        double ratingAvg = 0.0;
        long reviewCount = 0;
        if (!summaries.isEmpty()) {
            ratingAvg = round1(summaries.get(0).getRatingAvg());
            reviewCount = summaries.get(0).getReviewCount();
        }
        // 배달팁은 동적 배달팁 (DUDU-62)
        return new StoreDetailResponse(store, ratingAvg, reviewCount, dynamicDeliveryFeeService.quote(store));
    }

    // [3] 메뉴판 (DUDU-63: Redis 캐시 먼저, 없으면 DB에서 읽고 캐시에 저장) # 승민한테 동의 받음. but , 문제 생기면 형진 책임임 신고하십셔
    // @Transactional 을 붙이지 않음: 붙이면 캐시에 있어도 시작할 때 DB 커넥션을 먼저 잡아서 캐시 효과가 줄어듦
    public List<MenuResponse> findMenus(Long storeId) {
        List<MenuResponse> cached = menuBoardCache.find(storeId);
        if (cached != null) {
            return cached;
        }
        findStore(storeId);
        List<MenuResponse> result = new ArrayList<>();
        for (MenuEntity menu : menuRepository.findMenuBoard(storeId)) {
            result.add(new MenuResponse(menu));
        }
        menuBoardCache.save(storeId, result);
        return result;
    }

    // 가게 한 건 (없으면 404)
    private StoreEntity findStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "가게 없음"));
    }

    // 소수 첫째 자리 반올림 (null이면 0.0)
    private double round1(Double avg) {
        if (avg == null) {
            return 0.0;
        }
        return Math.round(avg * 10) / 10.0;
    }
}