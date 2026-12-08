package com.main2.delivery.customer.service.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.customer.dto.store.MenuResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.store.MenuBoardCacheRepository;
import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;
import com.main2.delivery.customer.service.deliveryfee.SurgeLevel;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoreServiceTest {

    @Mock StoreRepository storeRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock MenuRepository menuRepository;
    @Mock UserAddressRepository addressRepository;
    @Mock MenuBoardCacheRepository menuBoardCache;
    @Mock DynamicDeliveryFeeService dynamicDeliveryFeeService;
    @InjectMocks StoreService storeService;

    // 내 기본 주소 (안양)
    private static final double MY_LAT = 37.39;
    private static final double MY_LNG = 126.92;

    // 위도 1도 ≈ 111km 기준으로, 내 주소에서 북쪽으로 meters만큼 떨어진 위도
    private double latNorth(int meters) {
        return MY_LAT + meters / 111000.0;
    }

    // 동적 배달팁은 이 테스트의 관심사가 아니라 기본 배달팁 그대로 돌려줌 (DUDU-62)
    @BeforeEach
    void stubDeliveryFee() {
        given(dynamicDeliveryFeeService.quote(any())).willAnswer(inv -> {
            StoreEntity store = inv.getArgument(0);
            return new DeliveryFeeQuote(store.getDeliveryFee(), store.getDeliveryFee(), 1.0, 0, 1, SurgeLevel.NORMAL);
        });
        given(dynamicDeliveryFeeService.quoteAll(any())).willReturn(Map.of());
    }

    // 1번 사용자의 기본 주소를 안양으로 설정
    private void givenHome() {
        UserAddressEntity home = UserAddressEntity.builder()
                .address("경기 안양시")
                .lat(BigDecimal.valueOf(MY_LAT))
                .lng(BigDecimal.valueOf(MY_LNG))
                .defaultAddress(true)
                .build();
        given(addressRepository.findByUserIdAndDefaultAddressTrue(1L)).willReturn(Optional.of(home));
    }

    // 가짜 가게 (위도, 배달 반경만 다르게)
    private StoreEntity store(Long storeId, double lat, int radiusM) {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getId()).willReturn(storeId);
        given(store.getStoreName()).willReturn("테스트가게" + storeId);
        given(store.getLat()).willReturn(BigDecimal.valueOf(lat));
        given(store.getLng()).willReturn(BigDecimal.valueOf(MY_LNG));
        given(store.getDeliveryRadiusM()).willReturn(radiusM);
        given(store.getStatus()).willReturn("OPEN");
        return store;
    }

    @Test
    @DisplayName("반경 6km 가게는 5.5km 떨어진 주소에서 목록에 나온다 (후보 사각형이 6km 가게를 포함)")
    void radius6kmStoreAt5_5km() {
        givenHome();
        double storeLat = latNorth(5500);                       // 내 주소에서 북쪽 5.5km
        StoreEntity store = store(100L, storeLat, 6000);         // 배달 반경 6km

        given(storeRepository.findMaxDeliveryRadius()).willReturn(6000);
        List<StoreEntity> candidates = new ArrayList<>();
        candidates.add(store);
        given(storeRepository.findInBox(anyDouble(), anyDouble(), anyDouble(), anyDouble(), any()))
                .willReturn(candidates);
        given(reviewRepository.findRatingSummaries(anyList())).willReturn(new ArrayList<>());

        List<StoreListResponse> result = storeService.findStores(1L, null, 0, 20);

        // 1) 서비스가 DB에 넘긴 사각형의 북쪽 끝(maxLat)이 가게 위도보다 위에 있어야 함
        //    예전 5km 고정이면 maxLat ≈ 37.435라서 가게(≈37.4395)가 사각형 밖 → 이 검사에서 실패
        ArgumentCaptor<Double> maxLat = ArgumentCaptor.forClass(Double.class);
        verify(storeRepository).findInBox(anyDouble(), maxLat.capture(), anyDouble(), anyDouble(), any());
        assertThat(maxLat.getValue()).isGreaterThanOrEqualTo(storeLat);

        // 2) 실제 거리(약 5.5km)가 반경 6km 안이라 목록에 나옴
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getStoreId()).isEqualTo(100L);
    }

    @Test
    @DisplayName("반경 6km 가게라도 6.5km 떨어져 있으면 목록에 안 나온다")
    void radius6kmStoreAt6_5km() {
        givenHome();
        StoreEntity store = store(200L, latNorth(6500), 6000);  // 6.5km, 반경 6km

        given(storeRepository.findMaxDeliveryRadius()).willReturn(6000);
        List<StoreEntity> candidates = new ArrayList<>();
        candidates.add(store);
        given(storeRepository.findInBox(anyDouble(), anyDouble(), anyDouble(), anyDouble(), any()))
                .willReturn(candidates);

        List<StoreListResponse> result = storeService.findStores(1L, null, 0, 20);

        // 후보로 들어와도 실제 거리 계산에서 반경 밖이라 빠짐
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("가게가 하나도 없으면(최대 반경 null) 기본 3km로 사각형을 잡는다")
    void noStores() {
        givenHome();
        given(storeRepository.findMaxDeliveryRadius()).willReturn(null);
        given(storeRepository.findInBox(anyDouble(), anyDouble(), anyDouble(), anyDouble(), any()))
                .willReturn(new ArrayList<>());

        List<StoreListResponse> result = storeService.findStores(1L, null, 0, 20);

        // 기본 3km 사각형: maxLat = 37.39 + 3000/111000
        ArgumentCaptor<Double> maxLat = ArgumentCaptor.forClass(Double.class);
        verify(storeRepository).findInBox(anyDouble(), maxLat.capture(), anyDouble(), anyDouble(), any());
        assertThat(maxLat.getValue()).isEqualTo(latNorth(3000));
        assertThat(result).isEmpty();
    }

    // ===== 메뉴판 캐시 (DUDU-63) =====

    // 가짜 메뉴 한 개 (id는 DB가 정해 주는 값이라 테스트에서만 직접 넣음)
    private MenuEntity menu(Long menuId, String name, int price) {
        MenuEntity menu = MenuEntity.builder()
                .menuName(name)
                .description(name + " 설명")
                .price(price)
                .build();
        ReflectionTestUtils.setField(menu, "id", menuId);
        return menu;
    }

    @Test
    @DisplayName("메뉴판: 캐시에 있으면 DB를 전혀 안 읽고 캐시 값을 그대로 돌려준다")
    void menuBoardCacheHit() {
        List<MenuResponse> cached = List.of(new MenuResponse(menu(1L, "후라이드", 23000)));
        given(menuBoardCache.find(10L)).willReturn(cached);

        List<MenuResponse> result = storeService.findMenus(10L);

        assertThat(result).isSameAs(cached);
        verifyNoInteractions(storeRepository, menuRepository);   // 가게 확인·메뉴 조회 둘 다 안 함
        verify(menuBoardCache, never()).save(anyLong(), anyList());
    }

    @Test
    @DisplayName("메뉴판: 캐시에 없으면 DB에서 읽고, 읽은 메뉴판을 캐시에 저장한다")
    void menuBoardCacheMiss() {
        given(menuBoardCache.find(10L)).willReturn(null);
        given(storeRepository.findById(10L)).willReturn(Optional.of(mock(StoreEntity.class)));
        given(menuRepository.findMenuBoard(10L))
                .willReturn(List.of(menu(1L, "후라이드", 23000), menu(2L, "양념", 25000)));

        List<MenuResponse> result = storeService.findMenus(10L);

        assertThat(result).extracting(MenuResponse::getMenuId).containsExactly(1L, 2L);
        verify(menuBoardCache).save(10L, result);   // DB에서 읽은 그 목록을 저장
    }

    @Test
    @DisplayName("메뉴판: 캐시에 없고 가게도 없으면 404, 캐시에도 저장하지 않는다")
    void menuBoardStoreNotFound() {
        given(menuBoardCache.find(99L)).willReturn(null);
        given(storeRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> storeService.findMenus(99L)).isInstanceOf(BusinessException.class);
        verify(menuRepository, never()).findMenuBoard(anyLong());
        verify(menuBoardCache, never()).save(anyLong(), anyList());
    }
}
