package com.main2.delivery.owner.service.store;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.geocode.GeoCodingService;
import com.main2.delivery.common.geocode.GeoPoint;
import com.main2.delivery.core.entity.OwnerEntity;
import com.main2.delivery.core.entity.StoreCategoryEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.dto.store.StoreBasicInfoRequestDto;
import com.main2.delivery.owner.dto.store.StoreCategoryResponseDto;
import com.main2.delivery.owner.dto.store.StoreCreateRequestDto;
import com.main2.delivery.owner.dto.store.StoreCreateResponseDto;
import com.main2.delivery.owner.dto.store.StoreDetailResponseDto;
import com.main2.delivery.owner.dto.store.StoreNoticeRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatus;
import com.main2.delivery.owner.dto.store.StoreStatusRequestDto;
import com.main2.delivery.owner.dto.store.StoreStatusResponseDto;
import com.main2.delivery.owner.dto.store.StoreSummaryResponseDto;
import com.main2.delivery.owner.dto.store.StoreUpdateRequestDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.owner.OwnerRepository;
import com.main2.delivery.owner.repository.store.StoreCategoryRepository;
import com.main2.delivery.owner.repository.store.StoreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreService {

    private static final String PHONE_PATTERN = "\\d{2,4}-\\d{3,4}-\\d{4}";
    private static final String BUSINESS_NUMBER_PATTERN = "\\d{3}-\\d{2}-\\d{5}";
    static final int MAX_DESCRIPTION_LENGTH = 500;
    static final int MAX_NOTICE_LENGTH = 1000;

    private final StoreRepository storeRepository;
    private final StoreCategoryRepository storeCategoryRepository;
    private final OwnerRepository ownerRepository;
    private final GeoCodingService geoCodingService;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final StoreClosureService storeClosureService;

    // 1. 입점 신청: 주소를 좌표로 못 바꾸면 가게를 만들지 않는다
    @Transactional
    public StoreCreateResponseDto apply(Long ownerId, StoreCreateRequestDto request) {
        validateCreate(request);
        OwnerEntity owner = ownerRepository.findById(ownerId)
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.OWNER_NOT_FOUND));
        StoreCategoryEntity category = storeCategoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_CATEGORY_NOT_FOUND));
        GeoPoint point = geoCodingService.geocode(request.getAddress())
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_GEOCODING_FAILED));

        StoreEntity store = StoreEntity.builder()
                .owner(owner)
                .category(category)
                .storeName(request.getName().trim())
                .storePhone(request.getPhone())
                .businessNumber(request.getBusinessNumber())
                .address(request.getAddress().trim())
                .lat(point.getLat())
                .lng(point.getLng())
                .minOrderAmount(request.getMinOrderAmount())
                .deliveryFee(request.getDeliveryFee())
                .build();
        store.setStatus("PREPARING");
        StoreEntity saved = storeRepository.save(store);
        return StoreCreateResponseDto.from(saved);
    }

    // 2. 내 가게 목록
    public List<StoreSummaryResponseDto> getMyStores(Long ownerId) {
        List<StoreEntity> stores = storeRepository.findAllByOwnerIdOrderByIdAsc(ownerId);
        List<StoreSummaryResponseDto> result = new ArrayList<>();
        stores.forEach(store -> result.add(StoreSummaryResponseDto.from(store)));
        return result;
    }

    // 3. 가게 정보 조회 (지금 휴무 중이면 activeClosure 포함)
    public StoreDetailResponseDto getMyStore(Long ownerId, Long storeId) {
        return toDetail(storeOwnershipChecker.findMyStore(ownerId, storeId));
    }

    // 4. 가게 정보 수정: 엔티티 값만 바꾸면 트랜잭션이 끝날 때 UPDATE 된다
    @Transactional
    public StoreDetailResponseDto updateMyStore(Long ownerId, Long storeId, StoreUpdateRequestDto request) {
        validateUpdate(request);
        StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);
        store.setStorePhone(request.getPhone());
        store.setOpenTime(request.getOpenTime());
        store.setCloseTime(request.getCloseTime());
        store.setMinOrderAmount(request.getMinOrderAmount());
        store.setDeliveryFee(request.getDeliveryFee());
        store.setDeliveryRadiusM(request.getDeliveryRadiusM());
        store.setImageUrl(request.getLogoUrl());
        return toDetail(store);
    }

    // 4-1. 가게 기본 정보 수정 (이름·카테고리·주소). 주소가 바뀐 경우만 좌표를 다시 구하고, 못 구하면 아무것도 바꾸지 않는다
    // 지금은 점주가 바로 바꾼다. 관리자 페이지가 생기면 이 메서드를 "변경 요청 저장 → 관리자 승인 때 반영" 으로 바꾼다
    @Transactional
    public StoreDetailResponseDto updateBasicInfo(Long ownerId, Long storeId, StoreBasicInfoRequestDto request) {
        validateBasicInfo(request.getName(), request.getAddress(), request.getCategoryId());
        StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);
        StoreCategoryEntity category = storeCategoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_CATEGORY_NOT_FOUND));
        String address = request.getAddress().trim();
        if (!address.equals(store.getAddress())) {
            GeoPoint point = geoCodingService.geocode(address)
                    .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_GEOCODING_FAILED));
            store.setAddress(address);
            store.setLat(point.getLat());
            store.setLng(point.getLng());
        }
        store.setStoreName(request.getName().trim());
        store.setCategory(category);
        return toDetail(store);
    }

    // 4-2. 가게 소개·가게 알림 저장 (DUDU-98). 빈 값이면 지움(NULL)
    @Transactional
    public StoreDetailResponseDto updateNotice(Long ownerId, Long storeId, StoreNoticeRequestDto request) {
        StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);

        String description = normalize(request.getDescription());
        String notice = normalize(request.getNotice());

        if((description != null && description.length() > MAX_DESCRIPTION_LENGTH)
        || (notice != null && notice.length() > MAX_NOTICE_LENGTH)) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_NOTICE);
        }

        store.setDescription(description);
        store.setNotice(notice);

        return toDetail(store);
    }

    // 5. 영업 상태 변경: 고객 서버가 같은 DB 를 읽으므로 커밋되면 가게 목록·상세·주문 가능 여부에 바로 반영된다
    @Transactional
    public StoreStatusResponseDto changeStatus(Long ownerId, Long storeId, StoreStatusRequestDto request) {
        StoreStatus next = StoreStatus.from(request == null ? null : request.getStatus())
                .orElseThrow(() -> new BusinessException(OwnerErrorCode.STORE_INVALID_STATUS));
        StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);
        // 영업시간 없이 문을 열면 고객 앱에 영업시간이 비어 보이므로 OPEN 전에 입력을 요구한다
        if (next == StoreStatus.OPEN && (store.getOpenTime() == null || store.getCloseTime() == null)) {
            throw new BusinessException(OwnerErrorCode.STORE_OPEN_REQUIREMENTS_NOT_MET);
        }
        store.setStatus(next.name());   // 같은 상태로 다시 요청해도 그대로 성공 (멱등)
        return StoreStatusResponseDto.from(store);
    }

    // 6. 가게 카테고리 목록 (입점 신청 때 고르는 업종, 화면 순서대로)
    public List<StoreCategoryResponseDto> getCategories() {
        List<StoreCategoryResponseDto> result = new ArrayList<>();
        storeCategoryRepository.findAllByOrderBySortOrderAscIdAsc()
                .forEach(category -> result.add(StoreCategoryResponseDto.from(category)));
        return result;
    }

    // 입점 신청 입력값 검사
    private void validateCreate(StoreCreateRequestDto request) {
        validateBasicInfo(request.getName(), request.getAddress(), request.getCategoryId());
        if (request.getPhone() == null || !request.getPhone().matches(PHONE_PATTERN)) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_PHONE);
        }
        if (request.getBusinessNumber() == null || !request.getBusinessNumber().matches(BUSINESS_NUMBER_PATTERN)) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_BUSINESS_NUMBER);
        }
        if (request.getMinOrderAmount() == null || request.getMinOrderAmount() < 0
                || request.getDeliveryFee() == null || request.getDeliveryFee() < 0) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_AMOUNT);
        }
    }

    // 가게 정보 수정 입력값 검사 (영업시간은 둘 다 있거나 둘 다 없고, 같은 시각이면 안 된다)
    private void validateUpdate(StoreUpdateRequestDto request) {
        if (request.getPhone() == null || !request.getPhone().matches(PHONE_PATTERN)) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_PHONE);
        }
        if (request.getMinOrderAmount() == null || request.getMinOrderAmount() < 0
                || request.getDeliveryFee() == null || request.getDeliveryFee() < 0) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_AMOUNT);
        }
        if (request.getDeliveryRadiusM() == null || request.getDeliveryRadiusM() <= 0) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_DELIVERY_RADIUS);
        }
        if (request.getLogoUrl() != null && request.getLogoUrl().length() > 1000) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_LOGO_URL);
        }
        boolean hasOpen = request.getOpenTime() != null;
        boolean hasClose = request.getCloseTime() != null;
        if (hasOpen != hasClose || (hasOpen && request.getOpenTime().equals(request.getCloseTime()))) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_BUSINESS_HOURS);
        }
    }

    // 입점 신청·기본 정보 수정 공통 검사: 카테고리 필수, 이름 1~100자, 주소 1~255자
    private void validateBasicInfo(String name, String address, Long categoryId) {
        if (categoryId == null) {
            throw new BusinessException(OwnerErrorCode.STORE_CATEGORY_REQUIRED);
        }
        if (isBlank(name) || name.trim().length() > 100) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_NAME);
        }
        if (isBlank(address) || address.trim().length() > 255) {
            throw new BusinessException(OwnerErrorCode.STORE_INVALID_ADDRESS);
        }
    }

    // 앞뒤 공백을 빼고, 비었으면 null (DB 에 빈 문자열 대신 NULL 로)
    private String normalize(String value) {
        return isBlank(value) ? null : value.trim();
    }

    // 상세 응답 = 가게 + 지금 휴무 (영업 상태 칩 옆 "임시 휴무 중" 표시용)
    private StoreDetailResponseDto toDetail(StoreEntity store) {
        return StoreDetailResponseDto.from(store, storeClosureService.findActive(store.getId()).orElse(null));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
