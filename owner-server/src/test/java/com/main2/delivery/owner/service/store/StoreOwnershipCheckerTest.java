package com.main2.delivery.owner.service.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.store.StoreRepository;

// TDD: 구현보다 먼저 작성한 "내 가게" 확인 규칙 (DB는 가짜)
@ExtendWith(MockitoExtension.class)
class StoreOwnershipCheckerTest {

    @Mock
    StoreRepository storeRepository;

    StoreOwnershipChecker checker;

    @BeforeEach
    void setUp() {
        checker = new StoreOwnershipChecker(storeRepository);
    }

    private OwnerEntity owner(Long id) {
        OwnerEntity owner = OwnerEntity.builder()
                .loginId("owner" + id)
                .phone("0101234567" + id)
                .passwordHash("hash")
                .name("사장" + id)
                .build();
        ReflectionTestUtils.setField(owner, "id", id);
        return owner;
    }

    private StoreEntity store(Long storeId, OwnerEntity owner) {
        StoreEntity store = StoreEntity.builder()
                .owner(owner)
                .storeName("가게" + storeId)
                .build();
        ReflectionTestUtils.setField(store, "id", storeId);
        return store;
    }

    // ── findMyStore ─────────────────────────────

    @Test
    @DisplayName("findMyStore: 내 가게면 그 가게를 돌려준다")
    void findMyStore_mine() {
        StoreEntity myStore = store(10L, owner(7L));
        given(storeRepository.findById(10L)).willReturn(Optional.of(myStore));

        assertThat(checker.findMyStore(7L, 10L)).isSameAs(myStore);
    }

    @Test
    @DisplayName("findMyStore: 없는 가게면 404 STORE_NOT_FOUND")
    void findMyStore_notFound() {
        given(storeRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> checker.findMyStore(7L, 99L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_FOUND);
    }

    @Test
    @DisplayName("findMyStore: 다른 업주의 가게면 403 STORE_NOT_OWNER")
    void findMyStore_otherOwner() {
        given(storeRepository.findById(10L)).willReturn(Optional.of(store(10L, owner(8L))));

        assertThatThrownBy(() -> checker.findMyStore(7L, 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_OWNER);
    }

    @Test
    @DisplayName("findMyStore: 주인 없는 수집 가게면 403 STORE_NOT_OWNER")
    void findMyStore_noOwner() {
        given(storeRepository.findById(10L)).willReturn(Optional.of(store(10L, null)));

        assertThatThrownBy(() -> checker.findMyStore(7L, 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ── checkMyStore ────────────────────────────

    @Test
    @DisplayName("checkMyStore: 내 가게면 통과, 남의 가게면 403 STORE_NOT_OWNER")
    void checkMyStore() {
        given(storeRepository.findById(10L)).willReturn(Optional.of(store(10L, owner(7L))));
        given(storeRepository.findById(11L)).willReturn(Optional.of(store(11L, owner(8L))));

        assertThatCode(() -> checker.checkMyStore(7L, 10L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> checker.checkMyStore(7L, 11L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ── requireMine (이미 꺼낸 가게) ─────────────

    @Test
    @DisplayName("requireMine: 내 가게면 통과, 남의 가게·주인 없는 가게면 403 STORE_NOT_OWNER")
    void requireMine() {
        assertThatCode(() -> checker.requireMine(store(10L, owner(7L)), 7L)).doesNotThrowAnyException();

        assertThatThrownBy(() -> checker.requireMine(store(11L, owner(8L)), 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_OWNER);
        assertThatThrownBy(() -> checker.requireMine(store(12L, null), 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ── isMine ──────────────────────────────────

    @Test
    @DisplayName("isMine: 내 가게만 true (남의 가게·주인 없는 가게는 false)")
    void isMine() {
        assertThat(checker.isMine(store(10L, owner(7L)), 7L)).isTrue();
        assertThat(checker.isMine(store(11L, owner(8L)), 7L)).isFalse();
        assertThat(checker.isMine(store(12L, null), 7L)).isFalse();
    }
}