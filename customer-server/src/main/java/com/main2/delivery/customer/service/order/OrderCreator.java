package com.main2.delivery.customer.service.order;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;   
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.CouponStatus;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.core.entity.UserCouponEntity;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.order.OrderCreateRequest;
import com.main2.delivery.customer.exception.CouponErrorCode;
import com.main2.delivery.customer.exception.OrderErrorCode;
import com.main2.delivery.customer.exception.TimeDealErrorCode;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.cart.CartRedisRepository;
import com.main2.delivery.customer.repository.coupon.UserCouponRepository;
import com.main2.delivery.customer.repository.order.OrderItemRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.user.UserRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;
import com.main2.delivery.customer.service.timedeal.TimeDealService;
import com.main2.delivery.customer.util.DistanceUtils;

import lombok.RequiredArgsConstructor;

// 주문 검증-금액 계산-저장 (하나의 트랜젝션)
@Component 
@RequiredArgsConstructor 
public class OrderCreator {
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final UserAddressRepository userAddressRepository;
    private final StoreRepository storeRepository;
    private final MenuRepository menuRepository;
    private final CartRedisRepository cartRedisRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PaymentRepository paymentRepository;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;
    private final UserCouponRepository userCouponRepository;
    // DUDU-113 타임딜: 주문서에서 타임딜 할인액을 계산하려고 주입
    private final TimeDealService timeDealService;

    @Transactional 
    public OrderEntity create(Long userId, OrderCreateRequest req){
        UserEntity user = userRepository.findById(userId).orElseThrow(()->new BusinessException(CommonErrorCode.COMMON_NOT_FOUND, "사용자 없음"));

        // 내 주소만 (남의 주소 번호면 404)
        UserAddressEntity address = userAddressRepository.findByIdAndUserId(req.getAddressId(), userId)
                .orElseThrow(()->new BusinessException(OrderErrorCode.ORDER_ADDRESS_NOT_FOUND));

        // 장바구니 읽기
        Long storeId = cartRedisRepository.findStoreId(userId);
        Map<String, Integer> cartItems = cartRedisRepository.findItems(userId);
        if(storeId == null || cartItems.isEmpty()){
            throw new BusinessException(OrderErrorCode.ORDER_CART_EMPTY);
        }

        // 가게 검증: 영업 중 + 배달 반경 안
        // 가게 검증: 영업 중 + 배달 반경 안 (장바구니는 Redis라 DB를 다시 넣으면 없는 가게가 남아 있을 수 있음)
        StoreEntity store = storeRepository.findById(storeId).orElseThrow(()->new BusinessException(OrderErrorCode.ORDER_STORE_NOT_FOUND));
        if(!"OPEN".equals(store.getStatus())){
            throw new BusinessException(OrderErrorCode.ORDER_STORE_CLOSED);
        }
        double distance = DistanceUtils.meters(store.getLat(), store.getLng(), address.getLat(), address.getLng());
        if(distance > store.getDeliveryRadiusM()){
            throw new BusinessException(OrderErrorCode.ORDER_OUT_OF_DELIVERY_AREA);
        }

        // 검증1단계: 메뉴 검증 + 금액을 현재 DB 가격으로 다시 계산
        List<MenuEntity> menus = new ArrayList<>();
        List<Integer> quantities = new ArrayList<>();
        int menuAmount = 0;
        for(Map.Entry<String, Integer> entry : cartItems.entrySet()){
            MenuEntity menu = menuRepository.findById(Long.valueOf(entry.getKey()))
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_MENU_UNAVAILABLE));
            if(!menu.getStore().getId().equals(storeId) || !isOrderable(menu)){
                throw new BusinessException(OrderErrorCode.ORDER_MENU_UNAVAILABLE);
            }
            menus.add(menu);
            quantities.add(entry.getValue());
            menuAmount += menu.getPrice() * entry.getValue();
        }
        if (menuAmount < store.getMinOrderAmount()){
            throw new BusinessException(OrderErrorCode.ORDER_MIN_AMOUNT_NOT_MET);
        }

        // DUDU-113 후속: 타임딜 주문에는 쿠폰을 같이 쓸 수 없음 (쿠폰 검증보다 먼저 막음)
        if (req.getTimeDealId() != null && req.getCouponId() != null) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_WITH_COUPON);
        }

        // 쿠폰 검증 (DUDU-41): 내 쿠폰 + 사용 가능 + 최소 주문금액. 할인은 메뉴 금액을 넘지 않음
        LocalDateTime now = LocalDateTime.now();
        Long couponId = req.getCouponId();
        int discountAmount = 0;
        if (couponId != null) {
            UserCouponEntity coupon = userCouponRepository.findMine(couponId, userId)
                    .orElseThrow(() -> new BusinessException(CouponErrorCode.COUPON_NOT_FOUND));
            if (!coupon.isUsable(now)) {
                throw new BusinessException(CouponErrorCode.COUPON_NOT_USABLE);
            }
            if (menuAmount < coupon.getEvent().getMinOrderAmount()) {
                throw new BusinessException(CouponErrorCode.COUPON_MIN_ORDER_NOT_MET);
            }
            discountAmount = Math.min(coupon.getEvent().getDiscountAmount(), menuAmount);
        }

        // DUDU-113 타임딜: 타임딜 화면으로 들어온 주문만 대상 메뉴 1개 반값
        // 여기서는 할인액 계산 + 미리 막을 수 있는 것(마감·이미 참여)만 확인, 최종 선착순 판정은 결제 승인 직전
        Long timeDealId = req.getTimeDealId();
        int timeDealDiscount = 0;
        if (timeDealId != null) {
            timeDealDiscount = timeDealService.discountFor(timeDealId, userId, store, menus);
            // DUDU-113 타임딜: 할인은 메뉴 금액을 넘지 않게 (쿠폰과 같이 쓸 수 없어서 쿠폰 할인은 항상 0)
            timeDealDiscount = Math.min(timeDealDiscount, menuAmount);
        }

        // 검증1단계(배달팁): 지금 배달팁을 서버가 다시 계산하고, 주문서에서 본 금액과 다르면 알림 (DUDU-62)
        DeliveryFeeQuote feeQuote = dynamicDeliveryFeeService.quote(store);
        if (req.getExpectedDeliveryFee() != null && req.getExpectedDeliveryFee() != feeQuote.fee()) {
            throw new BusinessException(OrderErrorCode.ORDER_DELIVERY_FEE_CHANGED,
                    String.format("배달팁이 %,d원으로 바뀌었어요. 확인 후 다시 주문해주세요.", feeQuote.fee()));
        }

        // 저장 (주소 좌표 메뉴명 단가는 주문 시점 값 복사)
        OrderEntity order = OrderEntity.builder()
                    .orderKey(req.getOrderKey())
                    .user(user)
                    .store(store)
                    .menuAmount(menuAmount)
                    .deliveryFee(feeQuote.fee())       // 동적 배달팁을 주문에 복사 저장 (이후 정책이 바뀌어도 고정)
                    .deliveryAddress(address.getAddress())
                    .deliveryAddressDetail(address.getAddressDetail())
                    .deliveryLat(address.getLat())
                    .deliveryLng(address.getLng())
                    .requestNote(req.getRequestNote())
                    .paymentMethod(req.getPaymentMethod())
                    .couponId(couponId)
                    .discountAmount(discountAmount)
                    .timeDealId(timeDealId)                 // DUDU-113 타임딜: 타임딜 번호 저장
                    .timeDealDiscount(timeDealDiscount)     // DUDU-113 타임딜: 할인액 저장
                    .build();
        // 결제 승인 전까지는 결제대기 (업주·고객 내역에 안 보임, 업주 알림도 안 감)
        order.setStatus(OrderStatus.PAYMENT_PENDING);
        orderRepository.save(order);

        // 쿠폰 사용 확정: 조건부 UPDATE (그 사이 다른 주문이 먼저 썼으면 0건 → 주문 전체 롤백)
        if (couponId != null && userCouponRepository.use(
                couponId, userId, order.getId(), now, CouponStatus.ISSUED, CouponStatus.USED) == 0) {
            throw new BusinessException(CouponErrorCode.COUPON_NOT_USABLE);
        }

        for(int i = 0; i < menus.size(); i++){
            MenuEntity menu = menus.get(i);
            orderItemRepository.save(OrderItemEntity.builder()
                        .order(order)
                        .menu(menu)
                        .menuName(menu.getMenuName())
                        .unitPrice(menu.getPrice())
                        .quantity(quantities.get(i))
                        .build());
        }

        // 결제 준비: 결제 금액은 서버가 계산한 값으로 고정 (승인 요청 금액을 이 값과 비교)
        paymentRepository.save(PaymentEntity.builder()
                    .order(order)
                    .pgOrderId(newPgOrderId())
                    .amount(order.getTotalPrice())
                    .idempotencyKey(UUID.randomUUID().toString())
                    .build());

        // ORDER_CREATED(업주 알림·장바구니 비우기)는 결제 승인 후에 보냄 (PaymentService)
        return order;
    }

    // 토스에 보낼 주문번호: DDIP-20261201-1A2B3C4D (6~64자, 영문·숫자·- 만)
    private String newPgOrderId(){
        String date = LocalDate.now(ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        String random = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "DDIP-" + date + "-" + random;
    }

    // 주문 가능한 메뉴인지 (가격있음 + 품절-숨김-삭제 아님)
    private boolean isOrderable(MenuEntity menu){
        return menu.getPrice() != null && !menu.isSoldOut() && !menu.isHidden() && !menu.isDeleted();
    }
}