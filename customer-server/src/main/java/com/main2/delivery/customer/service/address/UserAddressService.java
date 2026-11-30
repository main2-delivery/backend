package com.main2.delivery.customer.service.address;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.geocode.GeoCodingService;
import com.main2.delivery.common.geocode.GeoPoint;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.address.UserAddressRequest;
import com.main2.delivery.customer.dto.address.UserAddressResponse;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserAddressService {

    private final UserAddressRepository addressRepository;
    private final UserRepository userRepository;
    // 카카오 주소 → 좌표 변환 (common 모듈, 앱에서 좌표 없이 주소만 보낼 때 사용)
    private final GeoCodingService geoCodingService;

    // [1] 내 주소 목록
    public List<UserAddressResponse> findMyAddresses(Long userId) {
        List<UserAddressEntity> entities =
                addressRepository.findByUserIdOrderByDefaultAddressDescIdDesc(userId);
        List<UserAddressResponse> result = new ArrayList<>();
        for (UserAddressEntity entity : entities) {
            result.add(new UserAddressResponse(entity));
        }
        return result;
    }

    // [2] 주소 등록 (내 첫 주소면 자동으로 기본 주소)
    @Transactional
    public UserAddressResponse create(Long userId, UserAddressRequest req) {
        checkRequest(req);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "사용자 없음"));
        boolean first = addressRepository.countByUserId(userId) == 0;
        UserAddressEntity entity = UserAddressEntity.builder()
                .user(user)
                .label(req.getLabel())
                .address(req.getAddress())
                .addressDetail(req.getAddressDetail())
                .lat(req.getLat())
                .lng(req.getLng())
                .defaultAddress(first)
                .build();
        addressRepository.save(entity);
        return new UserAddressResponse(entity);
    }

    // [3] 주소 수정 (내 주소만)
    @Transactional
    public UserAddressResponse update(Long userId, Long addressId, UserAddressRequest req) {
        checkRequest(req);
        UserAddressEntity entity = findMine(userId, addressId);
        entity.setLabel(req.getLabel());
        entity.setAddress(req.getAddress());
        entity.setAddressDetail(req.getAddressDetail());
        entity.setLat(req.getLat());
        entity.setLng(req.getLng());
        return new UserAddressResponse(entity);
    }

    // [4] 주소 삭제 (기본 주소를 지우면 남은 것 중 최근 주소가 기본이 됨)
    @Transactional
    public void delete(Long userId, Long addressId) {
        UserAddressEntity entity = findMine(userId, addressId);
        boolean wasDefault = entity.isDefaultAddress();
        addressRepository.delete(entity);
        if (wasDefault) {
            UserAddressEntity next = addressRepository.findFirstByUserIdOrderByIdDesc(userId)
                    .orElse(null);
            if (next != null) {
                next.setDefaultAddress(true);
            }
        }
    }

    // [5] 기본 주소 변경 (기본은 항상 하나)
    @Transactional
    public UserAddressResponse changeDefault(Long userId, Long addressId) {
        UserAddressEntity target = findMine(userId, addressId);
        UserAddressEntity old = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElse(null);
        if (old != null) {
            old.setDefaultAddress(false);
        }
        target.setDefaultAddress(true);
        return new UserAddressResponse(target);
    }

    // 내 주소 한 건 찾기 (없거나 남의 주소면 404)
    private UserAddressEntity findMine(Long userId, Long addressId) {
        return addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "주소 없음"));
    }

    // 필수값 확인 + 좌표가 없으면 주소로 채움 (주소가 비었거나 좌표를 못 구하면 400)
    private void checkRequest(UserAddressRequest req) {
        // 주소는 꼭 있어야 한다 (좌표를 구하는 재료이기도 함)
        if (req.getAddress() == null || req.getAddress().isBlank()) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "주소는 필수");
        }
        // 위도나 경도 중 하나라도 비었으면 카카오로 주소를 좌표로 바꿔서 둘 다 채운다
        // (앱이 좌표를 같이 보내면 그 값을 그대로 쓰고 카카오는 부르지 않음)
        if (req.getLat() == null || req.getLng() == null) {
            GeoPoint point = geoCodingService.geocode(req.getAddress())
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,
                            "주소를 좌표로 바꿀 수 없어요. 주소를 확인해 주세요"));
            req.setLat(point.getLat());
            req.setLng(point.getLng());
        }
    }
}