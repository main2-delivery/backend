package com.main2.delivery.owner.service.store;

import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.repository.store.StoreRepository;

import lombok.RequiredArgsConstructor;

// 업주의 "내 가게인지" 확인을 한 곳에서 (#32 PR D)
// 지금은 가게·메뉴·리뷰·주문 서비스에 같은 확인이 복사돼 있고 에러 코드도 제각각 → 이 부품으로 통일 (Sprint 2)
// 없는 가게 404 STORE_NOT_FOUND, 남의 가게(또는 주인 없는 수집 가게) 403 STORE_NOT_OWNER
@Component
@RequiredArgsConstructor
public class StoreOwnershipChecker {

    private final StoreRepository storeRepository;

    // 가게 번호로 꺼내서 내 가게인지 확인 -> 가게를 돌려줌
    public StoreEntity findMyStore(Long ownerId, Long storeId) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }

    // 확인만 (돌려줄 필요 없을 때)
    public void checkMyStore(Long ownerId, Long storeId) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }

    // 이미 꺼낸 가게(메뉴,리뷰,주문에서 꺼낸 것)가 내 것인지 확인 -> 아니면 403
    public void requireMine(StoreEntity store, Long ownerId) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }

    // 내 가게면 true (본인 에러 코드를 쓰고 싶을 때 예: 주문은 ORDER_NOT_OWNER)
    public boolean isMine(StoreEntity store, Long ownerId) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }
}
