package com.main2.delivery.customer.service.payment;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderItemEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.PaymentEntity;
import com.main2.delivery.core.entity.PaymentStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.customer.client.toss.TossConfirmResult;
import com.main2.delivery.customer.client.toss.TossPaymentResponse;
import com.main2.delivery.customer.dto.payment.PaymentConfirmRequest;
import com.main2.delivery.customer.dto.payment.PaymentConfirmResponse;
import com.main2.delivery.customer.exception.PaymentErrorCode;
import com.main2.delivery.customer.repository.order.OrderItemRepository;
import com.main2.delivery.customer.repository.payment.PaymentRepository;

import lombok.RequiredArgsConstructor;

// 결제 승인의 DB 부분 (짧은 트랜잭션들). 토스 호출은 PaymentService가 이 사이에서 함
@Component 
@RequiredArgsConstructor 
public class PaymentConfirmer {
    private final PaymentRepository paymentRepository;
    private final OrderItemRepository orderItemRepository;
    private final ApplicationEventPublisher eventPublisher;

    // [1] 승인 전 검증 + READY -> CONFRIMING (트랜잭션)
    @Transactional 
    public PaymentConfirmTarget start(Long userId, PaymentConfirmRequest req){
        PaymentEntity payment = paymentRepository.findByPgOrderId(req.getOrderId())
                .orElseThrow(()-> new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
        OrderEntity order = payment.getOrder();

        // 검증2단계: 내 주문인지 (남의 결제면 없는 것처럼 404)
        if(!order.getUser().getId().equals(userId)){
            throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND);
        }

        // 검증4단계 : 이미 결제된 결제/결제대기 가 아닌 주문(만료 등)은 승인 안함
        PaymentStatus status = payment.getStatus();
        if(status == PaymentStatus.DONE || status == PaymentStatus.PARTIAL_CANCELED || status == PaymentStatus.CANCELED){
            throw new BusinessException(PaymentErrorCode.PAYMENT_ALREADY_DONE);
        }
        if(order.getStatus() != OrderStatus.PAYMENT_PENDING){
            throw new BusinessException(PaymentErrorCode.PAYMENT_NOT_PAYABLE);
        }

        // 검증3단계 : 앱이 보낸 금액 == 서버가 고정해 둔 금액 (다르면 토스에 승인 요청 자체x)
        if(req.getAmount() != payment.getAmount()){
            throw new BusinessException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }

        // 검증11: 결제창을 띄운 사이 바뀐 것 (영업 종료/품절/가격 변경) -> 돈 나가기 전에 막음
        revalidate(order);

        // 실패했던 결제를 다시 시도하면 새 멱등키로
        if(status == PaymentStatus.FAILED){
            paymentRepository.resetForRetry(payment.getId(), UUID.randomUUID().toString(), PaymentStatus.FAILED, PaymentStatus.READY);
        }

        // 검증5단계 : READY -> CONFIRMING 조건부 변경. 동시에 온 2번째 요청은 0건
        // UPDATE payment SET status = 'CONFIRMING' WHERE payment_id = ? AND status = 'READY'
        if(paymentRepository.markConfirming(payment.getId()) == 0){
            throw new BusinessException(PaymentErrorCode.PAYMENT_IN_PROGRESS);
        }
        // 조건부 UPDATE가 영속성 컨텍스트 비워서, 최신 값 (멱등키) 다시 읽음
        PaymentEntity confirming = paymentRepository.findById(payment.getId()).orElseThrow();
        // DUDU-113 타임딜: 주문 번호와 타임딜 번호도 넘김 (토스 승인 직전 차감용)
        return new PaymentConfirmTarget(confirming.getId(), confirming.getPgOrderId(), confirming.getAmount(), confirming.getIdempotencyKey(),
                order.getId(), order.getTimeDealId());
    }

    // [2] 승인 기록 + 주문 접수 대기 + 업주 알림 (트랜잭션)
    @Transactional
    public PaymentConfirmResponse complete(Long paymentId, TossConfirmResult result){
        PaymentEntity payment = paymentRepository.findById(paymentId).orElseThrow(()->new BusinessException(PaymentErrorCode.PAYMENT_NOT_FOUND));
        TossPaymentResponse toss = result.payment();
        payment.approve(toss.paymentKey(), toss.method(), toss.approvedAtKst(), result.raw());

        OrderEntity order = payment.getOrder();
        order.setStatus(OrderStatus.PENDING);
        // 커밋 후: 장바구니 비우기 + 업주 서버 새 주문 알림 (orderEventListener)
        eventPublisher.publishEvent(OrderEvent.created(order));
        return new PaymentConfirmResponse(order, payment);
    }

    // [3] 실패 확정 (카드 거절 등) -> FAILED, 주문은 결제대기 그대로라 다시 결제 가능
    @Transactional 
    public void fail(Long paymentId, String code, String message, String raw){
        paymentRepository.findById(paymentId).ifPresent(p->p.fail(code, message, raw));
    }

    // [4] 결과를 모름 - 우리 설정 오류 -> READY로 되돌림 (같은 멱등키로 다시 시도 가능)
    @Transactional 
    public void release(Long paymentId){
        paymentRepository.releaseConfirming(paymentId);
    }

    // 검증 11단계: 결제창을 띄운 사이 바뀐것 -> 돈 나가기 전에 막음
    // 주문 재검증: 주문 생성 때와 같은 기준 + 가격이 주문 시점 단가와 같은지
    private void revalidate(OrderEntity order){
        if(!"OPEN".equals(order.getStore().getStatus())){
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_CHANGED, "지금은 주문할 수 없는 가게입니다.");
        }
        for(OrderItemEntity item : orderItemRepository.findByOrderId(order.getId())){
            MenuEntity menu = item.getMenu();
            boolean orderable = menu != null && menu.getPrice() != null && !menu.isSoldOut() && !menu.isHidden() && !menu.isDeleted();
            if(!orderable){
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_CHANGED, "주문할 수 없는 메뉴가 있습니다. 장바구니를 확인해주세요.");
            }
            if(!menu.getPrice().equals(item.getUnitPrice())){
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_CHANGED, "메뉴 가격이 바뀌었습니다. 다시 주문해주세요.");
            }
        }
    }
}