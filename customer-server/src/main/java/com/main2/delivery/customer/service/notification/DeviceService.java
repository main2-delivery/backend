package com.main2.delivery.customer.service.notification;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.UserDeviceEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.repository.notification.UserDeviceRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final UserDeviceRepository userDeviceRepository;
    private final UserRepository userRepository;

    // [1] 기기 등록 (로그인 후 앱이 부름, 여러 번 불러도 결과가 같음)
    @Transactional
    public void register(Long userId, String fcmToken) {
        checkToken(fcmToken);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "사용자 없음"));

        Optional<UserDeviceEntity> found = userDeviceRepository.findByFcmToken(fcmToken);
        if (found.isPresent()) {
            // 같은 폰에서 다른 계정으로 로그인했으면 주인을 바꿈 (이전 계정 알림이 이 폰으로 안 가게)
            found.get().setUser(user);
            return;
        }
        userDeviceRepository.save(UserDeviceEntity.builder()
                .user(user)
                .fcmToken(fcmToken)
                .build());
    }

    // [2] 기기 해제 (로그아웃 때 앱이 부름, 내 기기가 아니거나 없으면 아무것도 안 함)
    @Transactional
    public void unregister(Long userId, String fcmToken) {
        checkToken(fcmToken);
        Optional<UserDeviceEntity> found = userDeviceRepository.findByFcmToken(fcmToken);
        if (found.isPresent() && found.get().getUser().getId().equals(userId)) {
            userDeviceRepository.delete(found.get());
        }
    }

    // 토큰 확인 (비었거나 DB 칸보다 길면 400)
    private void checkToken(String fcmToken) {
        if (fcmToken == null || fcmToken.isBlank() || fcmToken.length() > 255) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "기기 토큰이 올바르지 않아요");
        }
    }
}