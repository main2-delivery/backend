package com.main2.delivery.customer.dto.favorite;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.FavoriteStoreEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.customer.repository.review.StoreRatingSummary;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;

import lombok.Getter;

// 찜 탭의 가게 한 칸 (가게 목록 카드와 같은 정보)
@Getter
public class FavoriteStoreResponse {
    private final Long storeId;
    private final String storeName;
    private final String categoryName;
    private final String imageUrl;
    private final int minOrderAmount;
    private final int deliveryFee;
    private final String status;        // OPEN / PREPARING / PAUSED / CLOSED
    private final double ratingAvg;     // 소수 첫째 자리
    private final long reviewCount;
    private final LocalDateTime favoritedAt;
    private final int baseDeliveryFee;
    private final String surgeLevel;

    public FavoriteStoreResponse(FavoriteStoreEntity favorite, StoreRatingSummary rating, DeliveryFeeQuote quote) {
        StoreEntity store = favorite.getStore();
        this.storeId = store.getId();
        this.storeName = store.getStoreName();
        this.categoryName = store.getCategory() == null ? null : store.getCategory().getCategoryName();
        this.imageUrl = store.getImageUrl();
        this.minOrderAmount = store.getMinOrderAmount();
        this.deliveryFee = quote == null ? store.getDeliveryFee() : quote.fee();   // 원래 줄 교체
        this.baseDeliveryFee = store.getDeliveryFee();
        this.surgeLevel = quote == null ? "NORMAL" : quote.level().name();
        this.status = store.getStatus();
        this.ratingAvg = (rating == null || rating.getRatingAvg() == null)
                ? 0.0 : Math.round(rating.getRatingAvg() * 10) / 10.0;
        this.reviewCount = rating == null ? 0 : rating.getReviewCount();
        this.favoritedAt = favorite.getCreatedAt();
    }
}