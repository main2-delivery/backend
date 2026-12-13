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
import com.main2.delivery.core.geo.GeoHash;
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

    // 추천순 점수 가중치 (DUDU-38). 별점 + 리뷰 수 - 거리 - 배달팁
    private static final double W_RATING = 0.4;
    private static final double W_REVIEW = 0.2;
    private static final double W_DISTANCE = 0.3;
    private static final double W_FEE = 0.1;
    // 배달팁 점수 계산 상한 (이 이상은 같은 감점)
    private static final int MAX_FEE_FOR_SCORE = 4000;
    // 베이지안 평균: 리뷰 10개만큼 전체 평균 쪽으로 당김 (리뷰 1개 5점 가게가 맨 위로 가는 것 방지)
    private static final int PRIOR_WEIGHT = 10;

    private final StoreRepository storeRepository;
    private final ReviewRepository reviewRepository;
    private final MenuRepository menuRepository;
    private final UserAddressRepository addressRepository;
    private final MenuBoardCacheRepository menuBoardCache;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;   // DUDU-62

    // [1] 배달 가능 가게 목록 (내 기본 주소 기준)
    @Transactional(readOnly = true)
    public List<StoreListResponse> findStores(Long userId, Long categoryId, StoreSort sort, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0 이상, size는 1~50");
        }
        UserAddressEntity home = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,
                        "기본 배달 주소를 먼저 설정해 주세요"));
        double myLat = home.getLat().doubleValue();
        double myLng = home.getLng().doubleValue();

        // 1. 위경도 사각형을 덮는 Geohash 칸들로 후보를 좁힘 (DUDU-38)
        //    사각형 크기 = 전체 가게 중 가장 큰 배달 반경
        Integer maxRadius = storeRepository.findMaxDeliveryRadius();
        int searchRangeM = DEFAULT_RADIUS_M;
        if (maxRadius != null) {
            searchRangeM = maxRadius;
        }
        // 위도 1도 ≈ 111km
        double latRange = searchRangeM / 111000.0;
        // 경도 1도의 길이는 위도가 높을수록 짧아져서 cos(위도)를 곱해 보정
        double lngRange = searchRangeM / (111000.0 * Math.cos(Math.toRadians(myLat)));
        // 사각형을 빈틈없이 덮는 칸 이름 목록 (반경 3km ≈ 77칸, 4km ≈ 126칸)
        List<String> cells = GeoHash.cellsCovering(
                myLat - latRange, myLat + latRange, myLng - lngRange, myLng + lngRange,
                GeoHash.STORE_PRECISION);
        // 위도 띠 전체가 아니라 이 칸들에 있는 가게만 읽음
        List<StoreEntity> candidates = storeRepository.findInCells(cells, categoryId);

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

        // 3. 평점·리뷰 수를 반경 안 가게 전체에 채움 (정렬에 필요해서 페이지 자르기 전에)
        fillRatings(inRange);

        // 4. 정렬: 영업 종료(CLOSED)는 항상 아래, 나머지는 정렬 기준대로
        sortStores(inRange, sort, searchRangeM);

        // 5. 요청한 페이지만큼 잘라냄
        List<StoreListResponse> result = new ArrayList<>();
        int from = page * size;
        int to = Math.min(from + size, inRange.size());
        for (int i = from; i < to; i++) {
            result.add(inRange.get(i));
        }

        if (!result.isEmpty()) {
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

    // 반경 안 가게들의 평점·리뷰 수를 쿼리 한 번으로 채움
    private void fillRatings(List<StoreListResponse> stores) {
        if (stores.isEmpty()) {
            return;
        }
        List<Long> storeIds = new ArrayList<>();
        for (StoreListResponse item : stores) {
            storeIds.add(item.getStoreId());
        }
        Map<Long, StoreRatingSummary> ratingMap = new HashMap<>();
        for (StoreRatingSummary summary : reviewRepository.findRatingSummaries(storeIds)) {
            ratingMap.put(summary.getStoreId(), summary);
        }
        for (StoreListResponse item : stores) {
            StoreRatingSummary summary = ratingMap.get(item.getStoreId());
            if (summary != null) {
                item.setRatingAvg(round1(summary.getRatingAvg()));
                item.setReviewCount(summary.getReviewCount());
            }
        }
    }

    // 정렬 기준에 맞게 줄 세움 (같으면 가까운 순)
    private void sortStores(List<StoreListResponse> stores, StoreSort sort, int searchRangeM) {
        double priorMean = priorMean(stores);
        long maxReviews = 1;
        for (StoreListResponse item : stores) {
            maxReviews = Math.max(maxReviews, item.getReviewCount());
        }
        Map<Long, Double> scores = new HashMap<>();
        for (StoreListResponse item : stores) {
            double bayes = bayesianRating(item, priorMean);
            if (sort == StoreSort.RATING) {
                scores.put(item.getStoreId(), bayes);
            } else {
                scores.put(item.getStoreId(), defaultScore(item, bayes, maxReviews, searchRangeM));
            }
        }

        stores.sort((a, b) -> {
            boolean aClosed = a.getStatus().equals("CLOSED");
            boolean bClosed = b.getStatus().equals("CLOSED");
            if (aClosed && !bClosed) {
                return 1;
            }
            if (!aClosed && bClosed) {
                return -1;
            }
            if (sort == StoreSort.DISTANCE) {
                return Integer.compare(a.getDistanceM(), b.getDistanceM());
            }
            if (sort == StoreSort.DELIVERY_FEE) {
                // 기본 배달팁 기준 (동적 배달팁은 페이지 가게만 계산해서 정렬에 못 씀)
                int byFee = Integer.compare(a.getBaseDeliveryFee(), b.getBaseDeliveryFee());
                if (byFee != 0) {
                    return byFee;
                }
                return Integer.compare(a.getDistanceM(), b.getDistanceM());
            }
            // DEFAULT, RATING: 점수 높은 순
            int byScore = Double.compare(scores.get(b.getStoreId()), scores.get(a.getStoreId()));
            if (byScore != 0) {
                return byScore;
            }
            return Integer.compare(a.getDistanceM(), b.getDistanceM());
        });
    }

    // 반경 안 가게 전체 리뷰의 평균 별점 (리뷰 수로 가중)
    private double priorMean(List<StoreListResponse> stores) {
        double sum = 0;
        long count = 0;
        for (StoreListResponse item : stores) {
            if (item.getReviewCount() > 0) {
                sum += item.getRatingAvg() * item.getReviewCount();
                count += item.getReviewCount();
            }
        }
        if (count == 0) {
            return 0;
        }
        return sum / count;
    }

    // 베이지안 평균 = (전체 평균 x 10 + 이 가게 별점 합) / (10 + 리뷰 수)
    private double bayesianRating(StoreListResponse item, double priorMean) {
        long n = item.getReviewCount();
        if (n == 0) {
            return priorMean;
        }
        return (PRIOR_WEIGHT * priorMean + item.getRatingAvg() * n) / (PRIOR_WEIGHT + n);
    }

    // 추천순 점수. 항목마다 0~1로 맞춘 뒤 가중치를 곱함
    private double defaultScore(StoreListResponse item, double bayes, long maxReviews, int searchRangeM) {
        double rating = bayes / 5.0;
        double review = Math.log(1 + item.getReviewCount()) / Math.log(1 + maxReviews);   // 리뷰 수는 로그 (많아질수록 차이 작게)
        double distance = item.getDistanceM() / (double) Math.max(searchRangeM, 1);
        double fee = Math.min(item.getBaseDeliveryFee(), MAX_FEE_FOR_SCORE) / (double) MAX_FEE_FOR_SCORE;
        return W_RATING * rating + W_REVIEW * review - W_DISTANCE * distance - W_FEE * fee;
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