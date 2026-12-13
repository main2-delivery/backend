package com.main2.delivery.customer.service.review;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.ReviewEntity;
import com.main2.delivery.customer.dto.review.MyReviewResponse;
import com.main2.delivery.customer.dto.review.ReviewListResponse;
import com.main2.delivery.customer.dto.review.ReviewRequest;
import com.main2.delivery.customer.dto.review.ReviewResponse;
import com.main2.delivery.customer.exception.ReviewErrorCode;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.review.StoreRatingSummary;
import com.main2.delivery.customer.repository.store.StoreRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final StoreRepository storeRepository;

    // [1] 가게 리뷰 목록 + 평균·개수 (수집 리뷰 포함, 최신순)
    @Transactional(readOnly = true)
    public ReviewListResponse findStoreReviews(Long storeId, int page, int size) {
        checkPage(page, size);
        if (!storeRepository.existsById(storeId)) {
            throw new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "가게 없음");
        }

        Page<ReviewEntity> result =
                reviewRepository.findByStoreIdOrderByCreatedAtDescIdDesc(storeId, PageRequest.of(page, size));
        List<ReviewResponse> reviews = new ArrayList<>();
        for (ReviewEntity review : result.getContent()) {
            reviews.add(new ReviewResponse(review));
        }

        List<Long> storeIds = new ArrayList<>();
        storeIds.add(storeId);
        List<StoreRatingSummary> summaries = reviewRepository.findRatingSummaries(storeIds);
        double ratingAvg = 0.0;
        long reviewCount = 0;
        if (!summaries.isEmpty()) {
            ratingAvg = round1(summaries.get(0).getRatingAvg());
            reviewCount = summaries.get(0).getReviewCount();
        }

        return new ReviewListResponse(ratingAvg, reviewCount, reviews,
                result.getNumber(), result.getSize(), result.hasNext());
    }

    // [2] 리뷰 작성 (배달 완료된 내 주문만, 주문당 1개)
    @Transactional
    public ReviewResponse create(Long userId, Long orderId, ReviewRequest req) {
        checkRating(req);
        OrderEntity order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new BusinessException(ReviewErrorCode.REVIEW_ORDER_NOT_FOUND));
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessException(ReviewErrorCode.REVIEW_ORDER_NOT_DELIVERED);
        }
        if (reviewRepository.existsByOrderId(orderId)) {
            throw new BusinessException(ReviewErrorCode.REVIEW_ALREADY_EXISTS);
        }

        ReviewEntity review = ReviewEntity.builder()
                .store(order.getStore())
                .user(order.getUser())
                .order(order)
                .rating(BigDecimal.valueOf(req.getRating()))
                .body(cleanBody(req.getBody()))
                .build();
        try {
            reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException e) {
            // 같은 주문에 동시에 두 번 작성하면 DB UNIQUE(order_id)가 막음
            throw new BusinessException(ReviewErrorCode.REVIEW_ALREADY_EXISTS);
        }
        return new ReviewResponse(review);
    }

    // [3] 내 리뷰 수정 (별점·본문만, 답글은 업주 쪽 컬럼이라 건드리지 않음)
    @Transactional
    public ReviewResponse update(Long userId, Long reviewId, ReviewRequest req) {
        checkRating(req);
        ReviewEntity review = findMine(userId, reviewId);
        review.setRating(BigDecimal.valueOf(req.getRating()));
        review.setBody(cleanBody(req.getBody()));
        return new ReviewResponse(review);
    }

    // [4] 내 리뷰 삭제
    @Transactional
    public void delete(Long userId, Long reviewId) {
        ReviewEntity review = findMine(userId, reviewId);
        reviewRepository.delete(review);
    }

    // [5] 내 리뷰 목록 (최신순, 가게 이름·주문 번호 포함)
    @Transactional(readOnly = true)
    public List<MyReviewResponse> findMyReviews(Long userId, int page, int size) {
        checkPage(page, size);
        Page<ReviewEntity> result =
                reviewRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page, size));
        List<MyReviewResponse> reviews = new ArrayList<>();
        for (ReviewEntity review : result.getContent()) {
            reviews.add(new MyReviewResponse(review));
        }
        return reviews;
    }

    // 내 리뷰 한 건 (없거나 남의 리뷰면 404)
    private ReviewEntity findMine(Long userId, Long reviewId) {
        return reviewRepository.findByIdAndUserId(reviewId, userId)
                .orElseThrow(() -> new BusinessException(ReviewErrorCode.REVIEW_NOT_FOUND));
    }

    // page는 0 이상, size는 1~50
    private void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0 이상, size는 1~50");
        }
    }

    // 별점은 1~5 정수 필수
    private void checkRating(ReviewRequest req) {
        if (req.getRating() == null || req.getRating() < 1 || req.getRating() > 5) {
            throw new BusinessException(ReviewErrorCode.REVIEW_INVALID_RATING);
        }
    }

    // 본문은 앞뒤 공백 제거, 비면 null로 저장
    private String cleanBody(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        return body.trim();
    }

    // 소수 첫째 자리 반올림 (null이면 0.0)
    private double round1(Double avg) {
        if (avg == null) {
            return 0.0;
        }
        return Math.round(avg * 10) / 10.0;
    }
}