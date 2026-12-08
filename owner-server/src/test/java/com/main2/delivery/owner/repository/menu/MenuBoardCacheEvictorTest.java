package com.main2.delivery.owner.repository.menu;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 메뉴판 캐시 지우기 단위 테스트 (DUDU-63).
 * 진짜 DB 트랜잭션 대신, 스프링이 커밋·롤백 때 하는 일(예약해 둔 afterCommit / afterCompletion 부르기)을
 * 테스트에서 직접 흉내 내서 "커밋된 뒤에만 지우는지"를 확인한다. Redis는 가짜(@Mock).
 */
@ExtendWith(MockitoExtension.class)
class MenuBoardCacheEvictorTest {

    @Mock StringRedisTemplate redis;

    MenuBoardCacheEvictor evictor;

    @BeforeEach
    void setUp() {
        evictor = new MenuBoardCacheEvictor(redis);
    }

    @AfterEach
    void tearDown() {
        // 다른 테스트에 "트랜잭션 중" 상태가 남지 않게 정리
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("트랜잭션 안이면 바로 지우지 않고, 커밋된 뒤에 menu-board:{가게번호}를 지운다")
    void deleteAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();   // "트랜잭션 시작"

        evictor.evictAfterCommit(10L);
        verify(redis, never()).delete(anyString());                // 아직 커밋 전 → 안 지움

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();                                    // "커밋 성공"
        }
        verify(redis).delete("menu-board:10");
    }

    @Test
    @DisplayName("롤백되면 캐시를 지우지 않는다 (메뉴가 안 바뀌었으니 캐시도 그대로)")
    void keepOnRollback() {
        TransactionSynchronizationManager.initSynchronization();

        evictor.evictAfterCommit(10L);
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);   // "롤백" (afterCommit 안 불림)
        }

        verify(redis, never()).delete(anyString());
    }

    @Test
    @DisplayName("트랜잭션 밖에서 부르면 바로 지운다")
    void deleteNowWithoutTransaction() {
        evictor.evictAfterCommit(10L);

        verify(redis).delete("menu-board:10");
    }

    @Test
    @DisplayName("Redis가 죽어 있어도 예외를 던지지 않는다 (메뉴 수정은 이미 성공, 캐시는 10분 뒤 사라짐)")
    void redisDown() {
        given(redis.delete(anyString())).willThrow(new RedisConnectionFailureException("Redis 꺼짐"));

        assertThatCode(() -> evictor.evictAfterCommit(10L)).doesNotThrowAnyException();
    }
}
