package com.main2.delivery.customer.service.tracking;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.main2.delivery.core.entity.OrderStatus;

// 주문 상태 진행 순서. 순서가 바뀌어 늦게 온 이벤트를 거르는 데 씀 (DUDU-105)
// REST 재시도·MQ 재전송으로 "조리 완료" 뒤에 "접수"가 늦게 올 수 있음
public final class OrderStatusFlow {
    // 앞으로만 가는 순서
    private static final List<OrderStatus> FORWARD = List.of(
        OrderStatus.PAYMENT_PENDING, OrderStatus.PENDING, OrderStatus.ACCEPTED,
        OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING, OrderStatus.DELIVERED);

    // 끝난 상태 (더 바뀌지 않음)
    private static final Set<OrderStatus> FINISHED = EnumSet.of(
        OrderStatus.DELIVERED, OrderStatus.REJECTED, OrderStatus.CANCELED, OrderStatus.PAYMENT_EXPIRED);

    private OrderStatusFlow(){
    }

    // 받은 이벤트 상태가 DB의 현재 상태보다 뒤쳐져있는지 (true면 화면에 보내지 않음)
    public static boolean isStale(OrderStatus incoming, OrderStatus current){
        if(current == null || incoming == current){
            return false;   // 주문을 못 찾았거나 같은 상태면 그대로 보냄
        }
        if(FINISHED.contains(current)){
            return true;    // 이미 끝난 주문에 다른 상태가 오면 늦게 온 것
        }
        int in = FORWARD.indexOf(incoming);
        if(in < 0){
            return false;   // 거절-취소 같은 끝 상태는 진행 중인 주문에 반영
        }
        return in < FORWARD.indexOf(current);
    }
}
