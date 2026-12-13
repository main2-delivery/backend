package com.main2.delivery.owner.controller.review;


import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.review.ReviewPageResponse;
import com.main2.delivery.owner.dto.review.ReviewReplyRequest;
import com.main2.delivery.owner.dto.review.ReviewResponse;
import com.main2.delivery.owner.service.review.ReviewService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor 
@RequestMapping("/api/owner")
public class ReviewController {
    
    private final ReviewService reviewService;
    
    @GetMapping("/stores/{storeId}/reviews")
    public ApiResponse<ReviewPageResponse> findReviews(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long storeId,
        @RequestParam(defaultValue = "false") boolean unanswered,
        @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
    return ApiResponse.ok(reviewService.findReviews(user.id(), storeId, unanswered, pageable));
    }

    @PutMapping("/reviews/{reviewId}/reply")
    public ApiResponse<ReviewResponse> putReply(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewReplyRequest req   
    ){
        return ApiResponse.ok(reviewService.putReply(user.id(), reviewId, req));
    }

    @DeleteMapping("/reviews/{reviewId}/reply")
    public ApiResponse<Void> deleteReply(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long reviewId
    ){
        reviewService.deleteReply(user.id(), reviewId);
        return ApiResponse.ok();
    }

}