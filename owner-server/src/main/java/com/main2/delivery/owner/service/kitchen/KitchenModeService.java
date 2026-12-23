package com.main2.delivery.owner.service.kitchen;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.StoreKitchenEntity;
import com.main2.delivery.owner.dto.kitchen.KitchenStatusResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 주방 모드 바꾸기 — 기본 / 자동 접수 / 바쁨 (DUDU-119). 점주가 주문판 위에서 고름
// 바꾸면 접수 대기 주문을 새 모드로 다시 예측해 추천 시간을 맞추고, 자동 접수·거절 대상이면 예약
@Slf4j
@Service
@RequiredArgsConstructor
public class KitchenModeService {

    private final StoreOwnershipChecker storeOwnershipChecker;
    private final KitchenStateWriter kitchenStateWriter;
    private final NewOrderCookingFlow newOrderCookingFlow;
    private final OrderRepository orderRepository;

    public KitchenStatusResponseDto getKitchen(Long ownerId, Long storeId) {
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        return KitchenStatusResponseDto.from(kitchenStateWriter.kitchen(storeId), 0);
    }

    public KitchenStatusResponseDto changeMode(Long ownerId, Long storeId, String mode) {
        KitchenMode next = parse(mode);
        storeOwnershipChecker.checkMyStore(ownerId, storeId);
        KitchenMode before = kitchenStateWriter.kitchen(storeId).getKitchenMode();
        StoreKitchenEntity kitchen = kitchenStateWriter.changeMode(storeId, next, LocalDateTime.now());
        if (before == next) {
            return KitchenStatusResponseDto.from(kitchen, 0);   // 같은 모드 → 대기 주문을 다시 예약하지 않음 (중복 예약 방지)
        }
        log.info("주방 모드 변경 storeId={} {} → {}", storeId, before, next);

        // 대기 주문 다시 예측 (+ 자동 처리 예약). 트랜잭션 밖이라 ml-python 호출이 DB 연결을 잡지 않음
        // 이전 모드로 걸어 둔 예약은 실행 때 모드가 달라 건너뜀
        int scheduled = 0;
        List<OrderEntity> pending = orderRepository.findByStoreIdAndStatusInOrderByIdAsc(storeId, EnumSet.of(OrderStatus.PENDING));
        for (OrderEntity order : pending) {
            if (newOrderCookingFlow.handle(order.getId(), storeId)) {
                scheduled++;
            }
        }
        return KitchenStatusResponseDto.from(kitchen, scheduled);
    }

    private static KitchenMode parse(String mode) {
        if (mode != null) {
            for (KitchenMode m : KitchenMode.values()) {
                if (m.name().equals(mode)) {
                    return m;
                }
            }
        }
        throw new BusinessException(OwnerErrorCode.KITCHEN_INVALID_MODE);
    }
}
