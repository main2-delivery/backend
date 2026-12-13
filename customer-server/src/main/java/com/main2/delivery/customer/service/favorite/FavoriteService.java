package com.main2.delivery.customer.service.favorite;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.FavoriteStoreEntity;
import com.main2.delivery.customer.dto.favorite.FavoriteStoreResponse;
import com.main2.delivery.customer.exception.FavoriteErrorCode;
import com.main2.delivery.customer.repository.favorite.FavoriteStoreRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.review.StoreRatingSummary;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FavoriteService {
    private final FavoriteStoreRepository favoriteStoreRepository;
    private final StoreRepository storeRepository;
    private final ReviewRepository reviewRepository;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;   // DUDU-62

    // [1] 내 찜 목록 (최신순). 별점·리뷰 수·동적 배달팁은 가게 목록과 같은 방식으로 한 번에
    @Transactional(readOnly = true)
    public List<FavoriteStoreResponse> getFavorites(Long userId) {
        List<FavoriteStoreEntity> favorites = favoriteStoreRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (favorites.isEmpty()) {
            return List.of();
        }
        List<Long> storeIds = favorites.stream().map(f -> f.getStore().getId()).toList();
        Map<Long, StoreRatingSummary> ratings = reviewRepository.findRatingSummaries(storeIds).stream()
                .collect(Collectors.toMap(StoreRatingSummary::getStoreId, summary -> summary));
        // 찜한 가게들의 동적 배달팁을 한 번에 (DUDU-62)
        Map<Long, DeliveryFeeQuote> quotes = dynamicDeliveryFeeService.quoteAll(
                favorites.stream().map(FavoriteStoreEntity::getStore).toList());
        return favorites.stream()
                .map(f -> new FavoriteStoreResponse(f, ratings.get(f.getStore().getId()),
                        quotes.get(f.getStore().getId())))
                .toList();
    }

    // [2] 찜하기 (여러 번 보내도 1건)
    @Transactional
    public void addFavorite(Long userId, Long storeId) {
        // INSERT IGNORE는 없는 가게(FK 위반)도 조용히 넘기므로 먼저 확인 → 404
        if (!storeRepository.existsById(storeId)) {
            throw new BusinessException(FavoriteErrorCode.FAVORITE_STORE_NOT_FOUND);
        }
        favoriteStoreRepository.insertIgnore(userId, storeId);
    }

    // [3] 찜 해제 (없어도 성공)
    @Transactional
    public void removeFavorite(Long userId, Long storeId) {
        favoriteStoreRepository.deleteMine(userId, storeId);
    }
}