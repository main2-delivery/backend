package com.main2.delivery.customer.controller.review;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.review.MyReviewResponse;
import com.main2.delivery.customer.dto.review.ReviewListResponse;
import com.main2.delivery.customer.dto.review.ReviewRequest;
import com.main2.delivery.customer.dto.review.ReviewResponse;
import com.main2.delivery.customer.service.review.ReviewService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    // [1] 가게 리뷰 목록 + 평균·개수
    @UserActivity(type = ActivityType.REVIEW_LIST_VIEW, targetId = "#storeId", condition = "#page == 0")
    @GetMapping("/stores/{storeId}/reviews")
    public ApiResponse<ReviewListResponse> findStoreReviews(
            @PathVariable Long storeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(reviewService.findStoreReviews(storeId, page, size));
    }

    // [2] 리뷰 작성
    @UserActivity(type = ActivityType.REVIEW_WRITE, targetId = "#orderId")
    @PostMapping("/orders/{orderId}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReviewResponse> create(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long orderId,
            @RequestBody ReviewRequest req) {
        return ApiResponse.ok(reviewService.create(loginUser.id(), orderId, req));
    }

    // [3] 내 리뷰 수정
    @PutMapping("/reviews/{reviewId}")
    public ApiResponse<ReviewResponse> update(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long reviewId,
            @RequestBody ReviewRequest req) {
        return ApiResponse.ok(reviewService.update(loginUser.id(), reviewId, req));
    }

    // [4] 내 리뷰 삭제
    @DeleteMapping("/reviews/{reviewId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long reviewId) {
        reviewService.delete(loginUser.id(), reviewId);
        return ApiResponse.ok();
    }

    // [5] 내 리뷰 목록
    @GetMapping("/reviews/me")
    public ApiResponse<List<MyReviewResponse>> findMyReviews(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(reviewService.findMyReviews(loginUser.id(), page, size));
    }
}