package com.main2.delivery.owner.service.store;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.StoreClosureEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.dto.store.StoreClosureRequestDto;
import com.main2.delivery.owner.dto.store.StoreClosureResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreClosureRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// 가게 임시 휴무 (DUDU-98): 등록·목록·해제
// 휴무 중 여부는 저장하지 않고 조회할 때 계산 (start_at <= 지금 < end_at) → 끝나는 시각이 지나면 저절로 풀림
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreClosureService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    static final int MAX_CLOSURE_DAYS = 30;
    static final int MAX_REASON_LENGTH = 200;

    private final StoreClosureRepository storeClosureRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;

    // 1. 지금·앞으로 휴무 목록 (시작 순). 지나간 휴무는 안 보임 (DB 엔 기록으로 남음)
    public List<StoreClosureResponseDto> getClosures(Long ownerId, Long storeId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        LocalDateTime now = now();
        List<StoreClosureResponseDto> result = new ArrayList<>();
        storeClosureRepository.findUpcoming(storeId, now)
                .forEach(closure -> result.add(StoreClosureResponseDto.from(closure, now)));
        return result;
    }

    // 2. 휴무 등록: 입력 검사 → 겹침 검사 → 저장
    @Transactional
    public StoreClosureResponseDto create(Long ownerId, Long storeId, StoreClosureRequestDto request) {
        StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);
        LocalDateTime now = now();


        if (request == null || request.getStartAt() == null || request.getEndAt() == null ){
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_CLOSURE);
        }
        LocalDateTime startAt = request.getStartAt();
        LocalDateTime endAt = request.getEndAt();

        // 이미 지나간 휴무는 등록하지 않음.
        if (!endAt.isAfter(startAt) || !endAt.isAfter(now)){
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_CLOSURE);
        }

        // 휴무 기간은 최대 30일
        if (endAt.isAfter(startAt.plusDays(MAX_CLOSURE_DAYS))) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_CLOSURE);
        }

        // 휴무 사유 설정
        String reason = request.getReason() == null ? "" : request.getReason().trim();
        if (reason.isEmpty() || reason.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_CLOSURE);
        }

        if(storeClosureRepository.existsOverlap(storeId, startAt, endAt)){
            throw new BusinessException(OwnerErrorCode.STORE_CLOSURE_OVERLAP);
        }


        StoreClosureEntity saved = storeClosureRepository.save(StoreClosureEntity.builder()
                .store(store)
                .startAt(request.getStartAt())
                .endAt(request.getEndAt())
                .reason(request.getReason().trim())
                .build());
        return StoreClosureResponseDto.from(saved, now);
    }

    // 3. 휴무 해제·취소: 진행 중이면 지금 끝냄(기록 남김), 시작 전이면 삭제, 이미 끝났으면 400
    @Transactional
    public void end(Long ownerId, Long storeId, Long closureId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        StoreClosureEntity closure = storeClosureRepository.findByIdAndStoreId(closureId, storeId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_CLOSURE_NOT_FOUND));
        LocalDateTime now = now();

        if(closure.hasEndedAt(now)){
            throw new BusinessException(OwnerErrorCode.STORE_CLOSURE_ALREADY_ENDED);
        }
        if(closure.getStartAt().isBefore(now)){
            closure.setEndAt(now);
        }else{
            storeClosureRepository.delete(closure);
        }
    }



    // 지금 휴무 중인 것 (가게 정보 조회 응답의 activeClosure). 내 가게 확인은 부르는 쪽에서 끝낸 뒤
    public Optional<StoreClosureResponseDto> findActive(Long storeId) {
        LocalDateTime now = now();
        return storeClosureRepository.findActive(storeId, now)
                .map(closure -> StoreClosureResponseDto.from(closure, now));
    }

    // 지금 시각 (한국 시간, 초 단위). DB DATETIME 이 초 단위라 맞춰 둔다. 테스트에서 시각을 고정하려고 따로 뺌
    LocalDateTime now() {
        return LocalDateTime.now(KST).withNano(0);
    }
}
