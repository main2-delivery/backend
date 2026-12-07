package com.main2.delivery.owner.repository.menu;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 고객 메뉴판 캐시 지우기 (DUDU-63)
// 캐시를 만드는 쪽은 고객 서버(MenuBoardCacheRepository), 업주 서버는 메뉴가 바뀌면 지우기만 한다
// 키: menu-board:{storeId} → 고객 서버와 같은 이름이어야 함 (바꾸면 양쪽 다 바꿀 것)
@Slf4j
@Repository
@RequiredArgsConstructor
public class MenuBoardCacheEvictor {

    private static final String KEY_PREFIX = "menu-board:"; // 고객 서버와 글자 하나까지 같아야함

    private final StringRedisTemplate redis;

    // 메뉴 변경이 DB에 커밋된 뒤에 캐시를 지운다 (롤백되면 안 지움)
    public void evictAfterCommit(Long storeId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { // isSynchronizationActive --> @Transactional 안에서 실행 중인가? 확인
            evict(storeId);   // 트랜잭션 밖에서 불렸으면 바로 지움
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() { // registerSynchronization --> 트랜잭션 종료시 예약
            @Override
            public void afterCommit() { // afterCommit --> 예약한 일이 실행되는 시점 / 커밋 성공시 불리고 , 롤백시 불리지 않음.
                evict(storeId);
            }
        });
    }

    // 실패해도 메뉴 수정은 이미 끝났으므로 예외를 던지지 않음 (캐시는 10분 뒤 자동으로 사라짐)
    private void evict(Long storeId) {
        try {
            redis.delete(KEY_PREFIX + storeId); // Redis에서 그 키 지우기
        } catch (RuntimeException e) {
            log.warn("메뉴판 캐시 삭제 실패 storeId={} : {}", storeId, e.getMessage());
        }
    }
}