package com.main2.delivery.customer.dto.review;

import java.util.List;

import lombok.Getter;

@Getter
public class ReviewListResponse {

    private double ratingAvg;
    private long reviewCount;
    private List<ReviewResponse> reviews;
    private int page;
    private int size;
    private boolean hasNext;    // 앱 무한 스크롤용

    public ReviewListResponse(double ratingAvg, long reviewCount, List<ReviewResponse> reviews,
                              int page, int size, boolean hasNext) {
        this.ratingAvg = ratingAvg;
        this.reviewCount = reviewCount;
        this.reviews = reviews;
        this.page = page;
        this.size = size;
        this.hasNext = hasNext;
    }
}