package com.main2.delivery.owner.service.review;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.ReviewEntity;
import com.main2.delivery.owner.dto.review.ReviewPageResponse;
import com.main2.delivery.owner.dto.review.ReviewReplyRequest;
import com.main2.delivery.owner.dto.review.ReviewResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.review.ReviewRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

// 리뷰는 메서드마다 직접 꺼내고(없으면 404), 내 가게 리뷰인지는 storeOwnershipChecker로 확인(남의 가게 403)
@Service
@RequiredArgsConstructor
public class ReviewService {
    private final ReviewRepository reviewRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;

    public ReviewPageResponse findReviews(Long ownerId, Long storeId, boolean unanswered, Pageable pageable) {
    storeOwnershipChecker.checkMyStore(ownerId, storeId);

    Slice<ReviewEntity> result = unanswered
            ? reviewRepository.findByStoreIdAndReplyIsNull(storeId, pageable)
            : reviewRepository.findByStoreId(storeId, pageable);

    List<ReviewResponse> reviews = result.getContent().stream()
            .map(ReviewResponse::new)
            .toList();

    return new ReviewPageResponse(reviews, result.getNumber(), result.hasNext());
    }

    @Transactional
    public ReviewResponse putReply(Long ownerId, Long reviewId, ReviewReplyRequest req){
        ReviewEntity reviewEntity = reviewRepository.findWithStoreById(reviewId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.REVIEW_NOT_FOUND));
        storeOwnershipChecker.requireMine(reviewEntity.getStore(), ownerId);

        reviewEntity.setReply(req.getReply());
        reviewEntity.setRepliedAt(LocalDateTime.now());

        return new ReviewResponse(reviewEntity);
    }

    @Transactional
    public void deleteReply(Long ownerId, Long reviewId){
        ReviewEntity reviewEntity = reviewRepository.findWithStoreById(reviewId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.REVIEW_NOT_FOUND));
        storeOwnershipChecker.requireMine(reviewEntity.getStore(), ownerId);

        reviewEntity.setReply(null);
        reviewEntity.setRepliedAt(null);
    }
}
