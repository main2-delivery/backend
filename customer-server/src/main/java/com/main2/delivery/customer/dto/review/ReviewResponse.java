package com.main2.delivery.customer.dto.review;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.ReviewEntity;

import lombok.Getter;

@Getter
public class ReviewResponse {

    private Long reviewId;
    private String nickname;
    private Double rating;          // 수집 리뷰는 null일 수 있음
    private String body;
    private String reply;
    private LocalDateTime createdAt;

    public ReviewResponse(ReviewEntity review) {
        this.reviewId = review.getId();
        this.nickname = displayName(review);
        if (review.getRating() != null) {
            this.rating = review.getRating().doubleValue();
        }
        this.body = review.getBody();
        this.reply = review.getReply();
        this.createdAt = review.getCreatedAt();
    }

    // 작성자 표시: 수집 리뷰는 "네이버 리뷰", 닉네임 없는 고객은 "띱 고객" (전화번호·이름은 내보내지 않음)
    private String displayName(ReviewEntity review) {
        if (review.getUser() == null) {
            return "네이버 리뷰";
        }
        String nickname = review.getUser().getNickname();
        if (nickname == null || nickname.isBlank()) {
            return "띱 고객";
        }
        return nickname;
    }
}