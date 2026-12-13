package com.main2.delivery.customer.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.customer.dto.search.SearchResponse;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.review.ReviewRepository;
import com.main2.delivery.customer.repository.store.MenuNameRow;
import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchServiceTest {

    @Mock StoreRepository storeRepository;
    @Mock MenuRepository menuRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock UserAddressRepository addressRepository;
    @Mock DynamicDeliveryFeeService dynamicDeliveryFeeService;
    @InjectMocks SearchService searchService;

    private static final double MY_LAT = 37.39;
    private static final double MY_LNG = 126.92;

    // 내 주소 근처(북쪽 500m) 가게 2곳: 교촌치킨(허니콤보), 엽기떡볶이(떡볶이, 순대)
    @BeforeEach
    void setUp() {
        UserAddressEntity home = UserAddressEntity.builder()
                .address("경기 안양시")
                .lat(BigDecimal.valueOf(MY_LAT))
                .lng(BigDecimal.valueOf(MY_LNG))
                .defaultAddress(true)
                .build();
        given(addressRepository.findByUserIdAndDefaultAddressTrue(1L)).willReturn(Optional.of(home));
        given(storeRepository.findMaxDeliveryRadius()).willReturn(3000);

        StoreEntity chicken = store(1L, "교촌치킨 안양점");
        StoreEntity tteok = store(2L, "엽기떡볶이 안양점");
        given(storeRepository.findInCells(anyList(), any())).willReturn(List.of(chicken, tteok));

        List<MenuNameRow> menus = new ArrayList<>();
        menus.add(menu(1L, "허니콤보"));
        menus.add(menu(2L, "떡볶이"));
        menus.add(menu(2L, "순대"));
        given(menuRepository.findSearchMenus(anyList())).willReturn(menus);

        given(reviewRepository.findRatingSummaries(anyList())).willReturn(new ArrayList<>());
        given(dynamicDeliveryFeeService.quoteAll(any())).willReturn(Map.of());
    }

    private StoreEntity store(Long storeId, String name) {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getId()).willReturn(storeId);
        given(store.getStoreName()).willReturn(name);
        given(store.getLat()).willReturn(BigDecimal.valueOf(MY_LAT + 500 / 111000.0));
        given(store.getLng()).willReturn(BigDecimal.valueOf(MY_LNG));
        given(store.getDeliveryRadiusM()).willReturn(3000);
        given(store.getStatus()).willReturn("OPEN");
        return store;
    }

    private MenuNameRow menu(Long storeId, String name) {
        MenuNameRow row = mock(MenuNameRow.class);
        given(row.getStoreId()).willReturn(storeId);
        given(row.getMenuName()).willReturn(name);
        return row;
    }

    @Test
    @DisplayName("메뉴 이름으로 찾으면 그 가게와 일치한 메뉴가 나온다")
    void menuMatch() {
        SearchResponse result = searchService.search(1L, "떡볶이", 0, 20);

        assertThat(result.getCorrectedQuery()).isNull();
        assertThat(result.getStores()).hasSize(1);
        assertThat(result.getStores().get(0).getStore().getStoreId()).isEqualTo(2L);
        assertThat(result.getStores().get(0).getMatchedMenus()).containsExactly("떡볶이");
    }

    @Test
    @DisplayName("초성만 입력해도 찾는다 (ㅎㄴㅋㅂ → 허니콤보)")
    void chosung() {
        SearchResponse result = searchService.search(1L, "ㅎㄴㅋㅂ", 0, 20);

        assertThat(result.getStores()).hasSize(1);
        assertThat(result.getStores().get(0).getMatchedMenus()).containsExactly("허니콤보");
    }

    @Test
    @DisplayName("오타 보정: 치킹 → 치킨 으로 다시 찾고 correctedQuery 를 알려 준다")
    void typo() {
        SearchResponse result = searchService.search(1L, "치킹", 0, 20);

        assertThat(result.getCorrectedQuery()).isEqualTo("치킨");
        assertThat(result.getStores()).hasSize(1);
        assertThat(result.getStores().get(0).getStore().getStoreId()).isEqualTo(1L);
        assertThat(result.getStores().get(0).isNameMatched()).isTrue();
    }

    @Test
    @DisplayName("엉뚱한 보정은 안 한다: 너무 짧거나(피) 비슷한 말이 없으면(짜장면) 결과 없음")
    void noWildCorrection() {
        SearchResponse short1 = searchService.search(1L, "피", 0, 20);
        assertThat(short1.getCorrectedQuery()).isNull();
        assertThat(short1.getStores()).isEmpty();

        SearchResponse far = searchService.search(1L, "짜장면", 0, 20);
        assertThat(far.getCorrectedQuery()).isNull();
        assertThat(far.getStores()).isEmpty();
    }
}