package com.main2.delivery.customer.dto.review;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.ReviewEntity;

import lombok.Getter;

@Getter
public class MyReviewResponse {

    private Long reviewId;
    private Long orderId;
    private Long storeId;
    private String storeName;
    private Double rating;
    private String body;
    private String reply;
    private LocalDateTime createdAt;

    public MyReviewResponse(ReviewEntity review) {
        this.reviewId = review.getId();
        // 시연 데이터 중 주문 없이 연결된 리뷰가 있을 수 있어서 null 확인
        if (review.getOrder() != null) {
            this.orderId = review.getOrder().getId();
        }
        this.storeId = review.getStore().getId();
        this.storeName = review.getStore().getStoreName();
        if (review.getRating() != null) {
            this.rating = review.getRating().doubleValue();
        }
        this.body = review.getBody();
        this.reply = review.getReply();
        this.createdAt = review.getCreatedAt();
    }
}