package com.main2.delivery.owner.controller.review;

import java.util.List;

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

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.owner.dto.review.ReviewPageResponse;
import com.main2.delivery.owner.dto.review.ReviewReplyRequest;
import com.main2.delivery.owner.dto.review.ReviewResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;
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
    return ApiResponse.ok(reviewService.findReviews(loginOwnerId(user), storeId, unanswered, pageable));
    }

    @PutMapping("/reviews/{reviewId}/reply")
    public ApiResponse<ReviewResponse> putReply(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewReplyRequest req   
    ){
        return ApiResponse.ok(reviewService.putReply(loginOwnerId(user), reviewId, req));
    }

    @DeleteMapping("/reviews/{reviewId}/reply")
    public ApiResponse<Void> deleteReply(
        @AuthenticationPrincipal LoginUser user,
        @PathVariable Long reviewId
    ){
        reviewService.deleteReply(loginOwnerId(user), reviewId);
        return ApiResponse.ok();
    }

    // 로그인 업주 id (가게·주문 컨트롤러와 같은 규칙, docs/auth.md)
    private Long loginOwnerId(LoginUser user) {
        if (user == null) {
            throw new BusinessException(CommonErrorCode.COMMON_UNAUTHORIZED);
        }
        if (!user.isOwner()) {
            throw new BusinessException(OwnerErrorCode.OWNER_ROLE_REQUIRED);
        }
        return user.id();
    }

}