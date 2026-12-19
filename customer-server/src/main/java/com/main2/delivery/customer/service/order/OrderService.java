package com.main2.delivery.customer.service.order;

import com.main2.delivery.customer.service.payment.PaymentRefundService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.customer.dto.order.OrderCancelRequest;
import com.main2.delivery.customer.dto.order.OrderCancelResponse;
import com.main2.delivery.customer.dto.order.OrderCreateRequest;
import com.main2.delivery.customer.dto.order.OrderCreateResponse;
import com.main2.delivery.customer.dto.order.OrderDetailResponse;
import com.main2.delivery.customer.dto.order.OrderListResponse;
import com.main2.delivery.customer.dto.order.OrderSummaryResponse;
import com.main2.delivery.customer.exception.OrderErrorCode;
import com.main2.delivery.customer.repository.order.OrderItemRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;
import com.main2.delivery.customer.service.timedeal.TimeDealService;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class OrderService {
    private final PaymentRefundService paymentRefundService;
    private final OrderRepository orderRepository;
    private final OrderCreator orderCreator;
    private final OrderItemRepository orderItemRepository;
    private final OrderCanceler orderCanceler;
    private final PaymentRepository paymentRepository;
    // DUDU-113 후속: 접수 전 취소 때 타임딜 수량을 돌려주려고 주입
    private final TimeDealService timeDealService;


    // [1] 주문 생성 = 결제 준비 (결제대기 주문 + 결제 READY)
    public OrderCreateResponse createOrder(Long userId, OrderCreateRequest req){
        checkRequest(req);

        // 같은 키로 이미 만든 주문이 있으면 그대로 반환(버튼 연타-재시도)
        OrderEntity existing = findByOrderKey(userId, req.getOrderKey());
        if(existing != null){
            return toCreateResponse(existing);
        }
        
        try{
            return toCreateResponse(orderCreator.create(userId, req));
        }catch(DataIntegrityViolationException e){
            // 같은 키로 '동시에' 들어온 두 번째 요청: DB UNIQUE에 막힘 -> 먼저 저장된 주문 반환
            OrderEntity saved = findByOrderKey(userId, req.getOrderKey());
            if(saved == null){
                throw e;
            }
            return toCreateResponse(saved);
        }
    }

    // [2] 내 주문 목록 (최신순)
    @Transactional (readOnly = true)
    public OrderListResponse getOrders(Long userId, int page, int size){
        if(page < 0 || size < 1 || size > 50){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "page는 0이상 , size는 1~50");
        }
        // 주문 + 가게 (EntityGraph로 한번에)
        Page<OrderEntity> result = orderRepository.findByUserIdOrderByIdDesc(userId, PageRequest.of(page, size));

        // 이 페이지 주문들의 메뉴를 IN 쿼리 한번으로 가져와서 주문별로 묶음
        List<Long> orderIds = result.getContent().stream().map(OrderEntity::getId).toList();
        Map<Long, List<OrderItemEntity>> itemsByOrder = orderIds.isEmpty()
                ? Map.of()
                : orderItemRepository.findByOrderIdIn(orderIds).stream()
                        .collect(Collectors.groupingBy(item -> item.getOrder().getId()));

        List<OrderSummaryResponse> orders = result.getContent().stream()
                .map(order -> new OrderSummaryResponse(order, itemsByOrder.getOrDefault(order.getId(), List.of())))
                .toList();
        return new OrderListResponse(result, orders);
    }

    // [3] 주문 상세 (남의 주문이면 404)
    @Transactional (readOnly = true)
    public OrderDetailResponse getOrder(Long userId, Long orderId){
        OrderEntity order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(()->new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        List<OrderItemEntity> items = orderItemRepository.findByOrderId(orderId);
        return new OrderDetailResponse(order, items);
    }

    // [4] 접수 전 주문 취소
    public OrderCancelResponse cancelOrder(Long userId, Long orderId, OrderCancelRequest req){
        String reason = (req == null || req.getReason() == null || req.getReason().isBlank())
                ? "고객 요청"
                : req.getReason().trim();
        if(reason.length() > 255){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "취소 사유는 255자 이하");
        }
        OrderEntity canceled;
        try{
            canceled = orderCanceler.cancel(userId, orderId, reason);
        }catch(ObjectOptimisticLockingFailureException e){
            // 점주 접수와 동시에 들어와서 version이 먼저 바뀐 경우 -> 409
            throw new BusinessException(OrderErrorCode.ORDER_CONCURRENT_UPDATE);
        }
        // 접수 전 취소가 커밋된 뒤 전액 환불 (실패해도 취소는 유지, 실패는 payment_cancel에 기록)
        paymentRefundService.refundAll(orderId, "고객 취소: " + reason);
        // DUDU-113 후속: 타임딜 주문이면 수량·참여 기록을 돌려줌 (같은 타임딜에 다시 참여 가능)
        timeDealService.releaseOnCancel(canceled.getTimeDealId(), userId, orderId);
        return new OrderCancelResponse(canceled);
    }

    // 같은 주문 키의 주문(다른 사람이 쓴 거면 409)
    private OrderEntity findByOrderKey(Long userId, String orderKey){
        OrderEntity order = orderRepository.findByOrderKey(orderKey).orElse(null);
        if(order != null && !order.getUser().getId().equals(userId)){
            throw new BusinessException(OrderErrorCode.ORDER_KEY_CONFLICT);
        }
        return order;
    }

    // 주문 + 결제 + 메뉴로 생성 응답 만들기 (같은 키 재요청이어도 같은 결제 정보를 돌려줌)
    private OrderCreateResponse toCreateResponse(OrderEntity order){
        PaymentEntity payment = paymentRepository.findByOrderId(order.getId()).orElse(null);
        List<OrderItemEntity> items = orderItemRepository.findByOrderId(order.getId());
        return new OrderCreateResponse(order, payment, items);
    }

    // 필수값 확인 (없으면 409)
    private void checkRequest(OrderCreateRequest req){
        if(req.getOrderKey() == null || req.getOrderKey().isBlank() || req.getOrderKey().length() > 64 || req.getAddressId() == null){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "주문 키와 배달 주소는 필수");
        }
        if(!"CARD".equals(req.getPaymentMethod()) && !"EASY_PAY".equals(req.getPaymentMethod())){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "결제 수단은 CARD 또는 EASY_PAY");
        }
    }
}