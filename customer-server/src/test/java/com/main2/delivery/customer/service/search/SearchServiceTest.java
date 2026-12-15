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

    // 내 주소 근처 가게 3곳
    // 교촌치킨(500m, 허니콤보), 엽기떡볶이(500m, 떡볶이·순대), 청년피자(1000m, 떡볶이·콜라)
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

        StoreEntity chicken = store(1L, "교촌치킨 안양점", 500);
        StoreEntity tteok = store(2L, "엽기떡볶이 안양점", 500);
        StoreEntity pizza = store(3L, "청년피자 평촌점", 1000);
        given(storeRepository.findInCells(anyList(), any())).willReturn(List.of(chicken, tteok, pizza));

        List<MenuNameRow> menus = new ArrayList<>();
        menus.add(menu(1L, "허니콤보"));
        menus.add(menu(2L, "떡볶이"));
        menus.add(menu(2L, "순대"));
        menus.add(menu(3L, "떡볶이"));
        menus.add(menu(3L, "콜라"));
        given(menuRepository.findSearchMenus(anyList())).willReturn(menus);

        given(reviewRepository.findRatingSummaries(anyList())).willReturn(new ArrayList<>());
        given(dynamicDeliveryFeeService.quoteAll(any())).willReturn(Map.of());
    }

    // 내 주소에서 북쪽으로 meters 만큼 떨어진 가짜 가게
    private StoreEntity store(Long storeId, String name, int meters) {
        StoreEntity store = mock(StoreEntity.class);
        given(store.getId()).willReturn(storeId);
        given(store.getStoreName()).willReturn(name);
        given(store.getLat()).willReturn(BigDecimal.valueOf(MY_LAT + meters / 111000.0));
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

    // ===== 검색 =====

    @Test
    @DisplayName("검색: 메뉴 이름으로 찾으면 그 가게들과 일치한 메뉴가 나온다 (가까운 순)")
    void menuMatch() {
        SearchResponse result = searchService.search(1L, "떡볶이", 0, 20);

        assertThat(result.getCorrectedQuery()).isNull();
        // 엽기떡볶이는 가게 이름도 일치해서 맨 위, 청년피자는 메뉴만 일치
        assertThat(result.getStores()).extracting(s -> s.getStore().getStoreId()).containsExactly(2L, 3L);
        assertThat(result.getStores().get(1).getMatchedMenus()).containsExactly("떡볶이");
    }

    @Test
    @DisplayName("검색: 초성만 입력해도 찾는다 (ㅎㄴㅋㅂ → 허니콤보)")
    void chosung() {
        SearchResponse result = searchService.search(1L, "ㅎㄴㅋㅂ", 0, 20);

        assertThat(result.getStores()).hasSize(1);
        assertThat(result.getStores().get(0).getMatchedMenus()).containsExactly("허니콤보");
    }

    @Test
    @DisplayName("검색: 오타 보정 치킹 → 치킨 으로 다시 찾고 correctedQuery 를 알려 준다")
    void typo() {
        SearchResponse result = searchService.search(1L, "치킹", 0, 20);

        assertThat(result.getCorrectedQuery()).isEqualTo("치킨");
        assertThat(result.getStores()).hasSize(1);
        assertThat(result.getStores().get(0).getStore().getStoreId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("검색: 엉뚱한 보정은 안 한다 (너무 짧은 '피' 는 보정 안 함, 비슷한 말이 없는 '짜장면' 은 결과 없음)")
    void noWildCorrection() {
        SearchResponse far = searchService.search(1L, "짜장면", 0, 20);
        assertThat(far.getCorrectedQuery()).isNull();
        assertThat(far.getStores()).isEmpty();

        SearchResponse shortQuery = searchService.search(1L, "피", 0, 20);
        assertThat(shortQuery.getCorrectedQuery()).isNull();
        assertThat(shortQuery.getStores()).extracting(s -> s.getStore().getStoreId()).containsExactly(3L);   // 청년피자는 '피' 포함
    }

    // ===== 자동완성 =====

    @Test
    @DisplayName("자동완성: 가게 이름 중간에 있어도 찾고, 가게 이름이 메뉴보다 먼저 (피자 → 청년피자)")
    void suggestStoreNameFirst() {
        assertThat(searchService.suggest(1L, "피자")).containsExactly("청년피자 평촌점");
        assertThat(searchService.suggest(1L, "떡")).containsExactly("엽기떡볶이 안양점", "떡볶이");
    }

    @Test
    @DisplayName("자동완성: 배달 가능 가게 안의 메뉴만, 가게 이름 다음에 메뉴 (전국 메뉴인 참이슬은 안 나옴)")
    void suggestMenuByCount() {
        // ㄸ: 가게 이름(엽기떡볶이)이 먼저, 그다음 메뉴(떡볶이, 2곳에서 팖)
        assertThat(searchService.suggest(1L, "ㄸ")).containsExactly("엽기떡볶이 안양점", "떡볶이");
        assertThat(searchService.suggest(1L, "참이슬")).isEmpty();
    }

    @Test
    @DisplayName("자동완성: 초성과 치다 만 글자도 이어진다")
    void suggestChosungAndHalfTyped() {
        assertThat(searchService.suggest(1L, "ㅊㄴㅍㅈ")).containsExactly("청년피자 평촌점");
        assertThat(searchService.suggest(1L, "교촌칰")).containsExactly("교촌치킨 안양점");
    }

    @Test
    @DisplayName("자동완성: 빈 검색어는 빈 목록")
    void suggestEmpty() {
        assertThat(searchService.suggest(1L, " ")).isEmpty();
    }
}