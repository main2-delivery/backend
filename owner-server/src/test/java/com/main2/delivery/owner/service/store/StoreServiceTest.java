package com.main2.delivery.owner.service.store;

import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.StoreCategoryEntity;
import com.main2.delivery.owner.dto.store.StoreBasicInfoRequestDto;
import com.main2.delivery.owner.dto.store.StoreCreateRequestDto;
import com.main2.delivery.owner.dto.store.StoreCreateResponseDto;
import com.main2.delivery.owner.dto.store.StoreClosureResponseDto;
import com.main2.delivery.owner.dto.store.StoreDetailResponseDto;
import com.main2.delivery.owner.dto.store.StoreNoticeRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatusRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatusResponseDto;
import com.main2.delivery.owner.dto.store.StoreUpdateRequestDto;
import com.main2.delivery.common.exception.ErrorCode;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.owner.repository.owner.OwnerRepository;
import com.main2.delivery.owner.repository.store.StoreCategoryRepository;
import com.main2.delivery.owner.repository.store.StoreRepository;
import com.main2.delivery.common.geocode.GeoCodingService;
import com.main2.delivery.common.geocode.GeoPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 가게 서비스 규칙 확인 (DB 없이 가짜 리포지토리로 실행)
@ExtendWith(MockitoExtension.class)
class StoreServiceTest {

    private static final Long OWNER_ID = 1L;
    private static final Long OTHER_OWNER_ID = 2L;
    private static final Long CATEGORY_ID = 1L;
    private static final GeoPoint POINT = new GeoPoint(new BigDecimal("37.3943000"), new BigDecimal("126.9568000"));

    @Mock StoreRepository storeRepository;
    @Mock StoreCategoryRepository storeCategoryRepository;
    @Mock OwnerRepository ownerRepository;
    @Mock GeoCodingService geoCodingService;
    @Mock StoreClosureService storeClosureService;   // 지금 휴무 조회 (기본: 휴무 없음 = Optional.empty)
    StoreService storeService;

    // 내 가게 확인은 공통 부품을 실제로 써서 404·403 규칙까지 확인 (리포지토리만 가짜)
    @BeforeEach
    void setUp() {
        storeService = new StoreService(storeRepository, storeCategoryRepository, ownerRepository, geoCodingService,
                new StoreOwnershipChecker(storeRepository), storeClosureService);
        // 1번 카테고리(치킨)는 있다고 둔다. 신청 전에 형식 오류로 끝나는 테스트는 안 쓰므로 lenient
        lenient().when(storeCategoryRepository.findById(CATEGORY_ID))
                .thenReturn(Optional.of(StoreCategoryEntity.builder().categoryName("치킨").sortOrder(1).build()));
    }

    private StoreCreateRequestDto createRequest() {
        return StoreCreateRequestDto.builder()
                .name("띱치킨 안양점")
                .address("경기도 안양시 동안구 시민대로 100")
                .phone("031-123-4567")
                .categoryId(CATEGORY_ID)
                .businessNumber("123-45-67890")
                .minOrderAmount(15000)
                .deliveryFee(3000)
                .build();
    }

    @Test
    @DisplayName("가게 카테고리 없이 입점 신청하면 400 STORE_CATEGORY_REQUIRED, 가게를 만들지 않는다")
    void apply_requiresCategory() {
        StoreCreateRequestDto request = createRequest();
        request.setCategoryId(null);

        assertError(() -> storeService.apply(OWNER_ID, request), OwnerErrorCode.STORE_CATEGORY_REQUIRED);
        verify(storeRepository, never()).save(any());
        verify(geoCodingService, never()).geocode(anyString());
    }

    @Test
    @DisplayName("가게 카테고리 목록은 화면 순서(sortOrder)대로 번호·이름을 돌려준다")
    void getCategories() {
        StoreCategoryEntity chicken = StoreCategoryEntity.builder().categoryName("치킨").sortOrder(1).build();
        StoreCategoryEntity pizza = StoreCategoryEntity.builder().categoryName("피자").sortOrder(2).build();
        ReflectionTestUtils.setField(chicken, "id", 1L);
        ReflectionTestUtils.setField(pizza, "id", 2L);
        given(storeCategoryRepository.findAllByOrderBySortOrderAscIdAsc()).willReturn(List.of(chicken, pizza));

        assertThat(storeService.getCategories())
                .extracting("categoryId", "categoryName")
                .containsExactly(tuple(1L, "치킨"), tuple(2L, "피자"));
    }

    private StoreUpdateRequestDto updateRequest() {
        return StoreUpdateRequestDto.builder()
                .phone("031-765-4321")
                .openTime(LocalTime.of(11, 0))
                .closeTime(LocalTime.of(23, 0))
                .minOrderAmount(15000)
                .deliveryFee(3000)
                .deliveryRadiusM(2000)
                .build();
    }

    private StoreEntity storeOwnedBy(Long ownerId) {
        OwnerEntity storeOwner = mock(OwnerEntity.class);
        given(storeOwner.getId()).willReturn(ownerId);
        StoreEntity store = StoreEntity.builder()
                .owner(storeOwner)
                .storeName("띱치킨")
                .storePhone("031-123-4567")
                .businessNumber("123-45-67890")
                .address("경기도 안양시")
                .lat(POINT.getLat())
                .lng(POINT.getLng())
                .build();
        ReflectionTestUtils.setField(store, "id", 10L);
        return store;
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    @DisplayName("입점 신청하면 주소 좌표가 채워지고 영업 상태는 준비 중으로 만들어진다")
    void apply_createsStoreWithCoordinates() {
        given(ownerRepository.findById(OWNER_ID)).willReturn(Optional.of(mock(OwnerEntity.class)));
        given(geoCodingService.geocode(anyString())).willReturn(Optional.of(POINT));
        given(storeRepository.save(any(StoreEntity.class))).willAnswer(inv -> {
            StoreEntity saved = inv.getArgument(0);
            assertThat(saved.getStatus()).isEqualTo("PREPARING");
            assertThat(saved.getDeliveryRadiusM()).isEqualTo(3000);
            assertThat(saved.getMinOrderAmount()).isEqualTo(15000);   // 신청 한 번에 금액까지 저장
            assertThat(saved.getDeliveryFee()).isEqualTo(3000);
            ReflectionTestUtils.setField(saved, "id", 99L);
            return saved;
        });

        StoreCreateResponseDto response = storeService.apply(OWNER_ID, createRequest());

        assertThat(response.getStoreId()).isEqualTo(99L);
        assertThat(response.getLat()).isEqualByComparingTo(POINT.getLat());
        assertThat(response.getLng()).isEqualByComparingTo(POINT.getLng());
    }

    @Test
    @DisplayName("주소를 좌표로 바꾸지 못하면 가게를 만들지 않는다")
    void apply_failsWhenGeocodingFails() {
        given(ownerRepository.findById(OWNER_ID)).willReturn(Optional.of(mock(OwnerEntity.class)));
        given(geoCodingService.geocode(anyString())).willReturn(Optional.empty());

        assertError(() -> storeService.apply(OWNER_ID, createRequest()), OwnerErrorCode.STORE_GEOCODING_FAILED);
        verify(storeRepository, never()).save(any());
    }

    @Test
    @DisplayName("사업자등록번호·전화번호 형식이 틀리면 400")
    void apply_invalidFormats() {
        StoreCreateRequestDto badBusinessNumber = createRequest();
        badBusinessNumber.setBusinessNumber("1234567890");
        StoreCreateRequestDto badPhone = createRequest();
        badPhone.setPhone("0311234567");

        assertError(() -> storeService.apply(OWNER_ID, badBusinessNumber), OwnerErrorCode.STORE_INVALID_BUSINESS_NUMBER);
        assertError(() -> storeService.apply(OWNER_ID, badPhone), OwnerErrorCode.STORE_INVALID_PHONE);
        verify(storeRepository, never()).save(any());
    }

    @Test
    @DisplayName("최소주문금액·배달팁이 없거나 음수면 400 STORE_INVALID_AMOUNT, 가게를 만들지 않는다")
    void apply_requiresAmounts() {
        StoreCreateRequestDto noMinOrder = createRequest();
        noMinOrder.setMinOrderAmount(null);
        StoreCreateRequestDto noDeliveryFee = createRequest();
        noDeliveryFee.setDeliveryFee(null);
        StoreCreateRequestDto negativeFee = createRequest();
        negativeFee.setDeliveryFee(-1);

        assertError(() -> storeService.apply(OWNER_ID, noMinOrder), OwnerErrorCode.STORE_INVALID_AMOUNT);
        assertError(() -> storeService.apply(OWNER_ID, noDeliveryFee), OwnerErrorCode.STORE_INVALID_AMOUNT);
        assertError(() -> storeService.apply(OWNER_ID, negativeFee), OwnerErrorCode.STORE_INVALID_AMOUNT);
        verify(storeRepository, never()).save(any());
        verify(geoCodingService, never()).geocode(anyString());
    }

    @Test
    @DisplayName("최소주문금액·배달팁 0원(최소주문 없음·무료 배달)으로도 입점 신청할 수 있다")
    void apply_allowsZeroAmounts() {
        StoreCreateRequestDto request = createRequest();
        request.setMinOrderAmount(0);
        request.setDeliveryFee(0);
        given(ownerRepository.findById(OWNER_ID)).willReturn(Optional.of(mock(OwnerEntity.class)));
        given(geoCodingService.geocode(anyString())).willReturn(Optional.of(POINT));
        given(storeRepository.save(any(StoreEntity.class))).willAnswer(inv -> inv.getArgument(0));

        storeService.apply(OWNER_ID, request);

        verify(storeRepository).save(any(StoreEntity.class));
    }

    @Test
    @DisplayName("없는 카테고리로 신청하면 400")
    void apply_failsWhenCategoryMissing() {
        given(ownerRepository.findById(OWNER_ID)).willReturn(Optional.of(mock(OwnerEntity.class)));
        given(storeCategoryRepository.findById(7L)).willReturn(Optional.empty());
        StoreCreateRequestDto request = createRequest();
        request.setCategoryId(7L);

        assertError(() -> storeService.apply(OWNER_ID, request), OwnerErrorCode.STORE_CATEGORY_NOT_FOUND);
    }

    @Test
    @DisplayName("다른 업주의 가게를 조회·수정하면 403")
    void otherOwnersStore_forbidden() {
        StoreEntity otherStore = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(otherStore));

        assertError(() -> storeService.getMyStore(OWNER_ID, 10L), OwnerErrorCode.STORE_NOT_OWNER);
        assertError(() -> storeService.updateMyStore(OWNER_ID, 10L, updateRequest()), OwnerErrorCode.STORE_NOT_OWNER);
    }

    private StoreBasicInfoRequestDto basicInfoRequest(String address) {
        return StoreBasicInfoRequestDto.builder().name(" 띱치킨 본점 ").categoryId(2L).address(address).build();
    }

    @Test
    @DisplayName("기본 정보 수정: 이름·카테고리·주소가 바뀌고, 주소가 바뀌면 좌표도 새로 구한다")
    void updateBasicInfo_updatesAll() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        StoreCategoryEntity pizza = StoreCategoryEntity.builder().categoryName("피자").sortOrder(2).build();
        GeoPoint moved = new GeoPoint(new BigDecimal("37.4000000"), new BigDecimal("126.9600000"));
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));
        given(storeCategoryRepository.findById(2L)).willReturn(Optional.of(pizza));
        given(geoCodingService.geocode("경기도 안양시 동안구 시민대로 200")).willReturn(Optional.of(moved));

        StoreDetailResponseDto response =
                storeService.updateBasicInfo(OWNER_ID, 10L, basicInfoRequest(" 경기도 안양시 동안구 시민대로 200 "));

        assertThat(response.getName()).isEqualTo("띱치킨 본점");          // 앞뒤 공백 제거
        assertThat(response.getCategoryName()).isEqualTo("피자");
        assertThat(response.getAddress()).isEqualTo("경기도 안양시 동안구 시민대로 200");
        assertThat(store.getLat()).isEqualByComparingTo("37.4000000");
        assertThat(store.getLng()).isEqualByComparingTo("126.9600000");
    }

    @Test
    @DisplayName("기본 정보 수정: 주소가 그대로면 좌표 변환을 부르지 않는다")
    void updateBasicInfo_sameAddressSkipsGeocoding() {
        StoreEntity store = storeOwnedBy(OWNER_ID);   // 주소 "경기도 안양시"
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));
        given(storeCategoryRepository.findById(2L))
                .willReturn(Optional.of(StoreCategoryEntity.builder().categoryName("피자").sortOrder(2).build()));

        storeService.updateBasicInfo(OWNER_ID, 10L, basicInfoRequest("경기도 안양시"));

        verify(geoCodingService, never()).geocode(anyString());
        assertThat(store.getLat()).isEqualByComparingTo(POINT.getLat());
    }

    @Test
    @DisplayName("기본 정보 수정: 새 주소를 좌표로 못 바꾸면 400, 이름·카테고리·주소 모두 그대로")
    void updateBasicInfo_geocodingFailedKeepsStore() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));
        given(storeCategoryRepository.findById(2L))
                .willReturn(Optional.of(StoreCategoryEntity.builder().categoryName("피자").sortOrder(2).build()));
        given(geoCodingService.geocode(anyString())).willReturn(Optional.empty());

        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 10L, basicInfoRequest("없는 주소")),
                OwnerErrorCode.STORE_GEOCODING_FAILED);
        assertThat(store.getStoreName()).isEqualTo("띱치킨");
        assertThat(store.getAddress()).isEqualTo("경기도 안양시");
        assertThat(store.getCategory()).isNull();
    }

    @Test
    @DisplayName("기본 정보 수정: 이름 빈칸·카테고리 없음·없는 카테고리면 400, 남의 가게면 403")
    void updateBasicInfo_invalid() {
        StoreBasicInfoRequestDto blankName = basicInfoRequest("경기도 안양시");
        blankName.setName("  ");
        StoreBasicInfoRequestDto noCategory = basicInfoRequest("경기도 안양시");
        noCategory.setCategoryId(null);
        StoreBasicInfoRequestDto blankAddress = basicInfoRequest(" ");

        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 10L, blankName), OwnerErrorCode.STORE_INVALID_NAME);
        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 10L, noCategory), OwnerErrorCode.STORE_CATEGORY_REQUIRED);
        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 10L, blankAddress), OwnerErrorCode.STORE_INVALID_ADDRESS);

        StoreEntity mine = storeOwnedBy(OWNER_ID);
        StoreEntity others = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(mine));
        given(storeCategoryRepository.findById(7L)).willReturn(Optional.empty());
        StoreBasicInfoRequestDto unknownCategory = basicInfoRequest("경기도 안양시");
        unknownCategory.setCategoryId(7L);
        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 10L, unknownCategory), OwnerErrorCode.STORE_CATEGORY_NOT_FOUND);

        given(storeRepository.findById(11L)).willReturn(Optional.of(others));
        assertError(() -> storeService.updateBasicInfo(OWNER_ID, 11L, basicInfoRequest("경기도 안양시")),
                OwnerErrorCode.STORE_NOT_OWNER);
    }

    @Test
    @DisplayName("없는 가게를 조회하면 404")
    void getMyStore_notFound() {
        given(storeRepository.findById(10L)).willReturn(Optional.empty());

        assertError(() -> storeService.getMyStore(OWNER_ID, 10L), OwnerErrorCode.STORE_NOT_FOUND);
    }

    @Test
    @DisplayName("내 가게 정보를 수정하면 최소주문금액·배달팁·반경·영업시간이 바뀐다")
    void updateMyStore_updatesInfo() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        StoreDetailResponseDto response = storeService.updateMyStore(OWNER_ID, 10L, updateRequest());

        assertThat(response.getMinOrderAmount()).isEqualTo(15000);
        assertThat(response.getDeliveryFee()).isEqualTo(3000);
        assertThat(response.getDeliveryRadiusM()).isEqualTo(2000);
        assertThat(response.getOpenTime()).isEqualTo(LocalTime.of(11, 0));
        assertThat(response.getPhone()).isEqualTo("031-765-4321");
    }

    @Test
    @DisplayName("금액이 음수, 반경이 0, 영업시간이 하나만 있으면 400")
    void updateMyStore_invalidValues() {
        StoreUpdateRequestDto negativeFee = updateRequest();
        negativeFee.setDeliveryFee(-1);
        StoreUpdateRequestDto zeroRadius = updateRequest();
        zeroRadius.setDeliveryRadiusM(0);
        StoreUpdateRequestDto onlyOpen = updateRequest();
        onlyOpen.setCloseTime(null);

        assertError(() -> storeService.updateMyStore(OWNER_ID, 10L, negativeFee), OwnerErrorCode.STORE_INVALID_AMOUNT);
        assertError(() -> storeService.updateMyStore(OWNER_ID, 10L, zeroRadius), OwnerErrorCode.STORE_INVALID_DELIVERY_RADIUS);
        assertError(() -> storeService.updateMyStore(OWNER_ID, 10L, onlyOpen), OwnerErrorCode.STORE_INVALID_BUSINESS_HOURS);
    }

    @Test
    @DisplayName("영업 상태를 바꾸면 소문자로 보내도 대문자 값으로 저장된다")
    void changeStatus_updatesStatus() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        StoreStatusResponseDto response = storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto("paused"));

        assertThat(response.getStatus()).isEqualTo("PAUSED");
        assertThat(store.getStatus()).isEqualTo("PAUSED");
    }

    @Test
    @DisplayName("영업시간이 있으면 OPEN 으로 바꿀 수 있다")
    void changeStatus_openWithBusinessHours() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        store.setOpenTime(LocalTime.of(11, 0));
        store.setCloseTime(LocalTime.of(23, 0));
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        StoreStatusResponseDto response = storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto("OPEN"));

        assertThat(response.getStatus()).isEqualTo("OPEN");
    }

    @Test
    @DisplayName("영업시간이 비어 있으면 OPEN 으로 바꿀 수 없다")
    void changeStatus_openWithoutBusinessHours() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        store.setStatus("PREPARING");
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        assertError(() -> storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto("OPEN")),
                OwnerErrorCode.STORE_OPEN_REQUIREMENTS_NOT_MET);
        assertThat(store.getStatus()).isEqualTo("PREPARING");
    }

    @Test
    @DisplayName("없는 상태 값이나 빈 값이면 400 (가게 조회 전에 막는다)")
    void changeStatus_invalidStatus() {
        assertError(() -> storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto("SLEEPING")),
                OwnerErrorCode.STORE_INVALID_STATUS);
        assertError(() -> storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto(null)),
                OwnerErrorCode.STORE_INVALID_STATUS);
        assertError(() -> storeService.changeStatus(OWNER_ID, 10L, null), OwnerErrorCode.STORE_INVALID_STATUS);
        verify(storeRepository, never()).findById(any());
    }

    @Test
    @DisplayName("다른 업주의 가게 상태를 바꾸면 403")
    void changeStatus_otherOwnersStore() {
        StoreEntity otherStore = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(otherStore));

        assertError(() -> storeService.changeStatus(OWNER_ID, 10L, new StoreStatusRequestDto("CLOSED")),
                OwnerErrorCode.STORE_NOT_OWNER);
    }

    // ===== DUDU-98 가게 소개·알림, 지금 휴무 =====

    @Test
    @DisplayName("가게 정보 조회에 지금 휴무(activeClosure)와 소개·알림이 같이 나간다")
    void getMyStore_includesActiveClosureAndNotice() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        store.setDescription("30년 전통 떡볶이");
        store.setNotice("12/25 휴무입니다");
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));
        StoreClosureResponseDto closure = StoreClosureResponseDto.builder().closureId(5L)
                .startAt(LocalDateTime.of(2026, 12, 3, 12, 0)).endAt(LocalDateTime.of(2026, 12, 3, 23, 59))
                .reason("재료 소진").active(true).build();
        given(storeClosureService.findActive(10L)).willReturn(Optional.of(closure));

        StoreDetailResponseDto result = storeService.getMyStore(OWNER_ID, 10L);

        assertThat(result.getActiveClosure().getReason()).isEqualTo("재료 소진");
        assertThat(result.getDescription()).isEqualTo("30년 전통 떡볶이");
        assertThat(result.getNotice()).isEqualTo("12/25 휴무입니다");
    }

    @Test
    @DisplayName("휴무가 없으면 activeClosure 는 null")
    void getMyStore_noActiveClosure() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        assertThat(storeService.getMyStore(OWNER_ID, 10L).getActiveClosure()).isNull();
    }

    @Test
    @DisplayName("소개·알림 저장: 앞뒤 공백을 빼고 저장한다")
    void updateNotice_trimsAndSaves() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        StoreDetailResponseDto result = storeService.updateNotice(OWNER_ID, 10L,
                new StoreNoticeRequestDto("  30년 전통  ", " 12/25 휴무\n주차 가능 "));

        assertThat(store.getDescription()).isEqualTo("30년 전통");
        assertThat(store.getNotice()).isEqualTo("12/25 휴무\n주차 가능");
        assertThat(result.getNotice()).isEqualTo("12/25 휴무\n주차 가능");
    }

    @Test
    @DisplayName("소개·알림이 빈 값(공백만·null)이면 지운다(NULL)")
    void updateNotice_blankClears() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        store.setDescription("예전 소개");
        store.setNotice("예전 알림");
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        storeService.updateNotice(OWNER_ID, 10L, new StoreNoticeRequestDto("   ", null));

        assertThat(store.getDescription()).isNull();
        assertThat(store.getNotice()).isNull();
    }

    @Test
    @DisplayName("소개 500자·알림 1,000자는 되고, 넘으면 400 STORE_INVALID_NOTICE 이고 둘 다 안 바뀐다")
    void updateNotice_length() {
        StoreEntity store = storeOwnedBy(OWNER_ID);
        store.setDescription("예전 소개");
        store.setNotice("예전 알림");
        given(storeRepository.findById(10L)).willReturn(Optional.of(store));

        assertError(() -> storeService.updateNotice(OWNER_ID, 10L, new StoreNoticeRequestDto("가".repeat(501), "새 알림")),
                OwnerErrorCode.STORE_INVALID_NOTICE);
        assertError(() -> storeService.updateNotice(OWNER_ID, 10L, new StoreNoticeRequestDto("새 소개", "가".repeat(1001))),
                OwnerErrorCode.STORE_INVALID_NOTICE);
        assertThat(store.getDescription()).isEqualTo("예전 소개");
        assertThat(store.getNotice()).isEqualTo("예전 알림");

        storeService.updateNotice(OWNER_ID, 10L, new StoreNoticeRequestDto("가".repeat(500), "가".repeat(1000)));
        assertThat(store.getDescription()).hasSize(500);
        assertThat(store.getNotice()).hasSize(1000);
    }

    @Test
    @DisplayName("다른 업주의 가게 소개·알림을 바꾸면 403")
    void updateNotice_otherOwnersStore() {
        StoreEntity otherStore = storeOwnedBy(OTHER_OWNER_ID);
        given(storeRepository.findById(10L)).willReturn(Optional.of(otherStore));

        assertError(() -> storeService.updateNotice(OWNER_ID, 10L, new StoreNoticeRequestDto("소개", "알림")),
                OwnerErrorCode.STORE_NOT_OWNER);
    }
}
