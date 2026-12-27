package com.main2.delivery.owner.service.order;

import com.main2.delivery.core.entity.OrderStatus;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

// 점주 화면의 매출 기준 (12-27): 접수 이후(접수~배달 완료) 주문의 메뉴 금액
// 오늘 요약·매출 리포트(기간별·메뉴별·시간대별)·인기 메뉴가 모두 이 값을 써서 화면끼리 숫자가 어긋나지 않게 한다
// 접수 대기는 아직 매출이 아니고, 취소(환불)·거절되면 상태가 바뀌므로 다음 조회부터 매출에서 빠진다
public final class SalesStatuses {

    public static final Set<OrderStatus> COUNTED = Collections.unmodifiableSet(EnumSet.of(
            OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED, OrderStatus.DELIVERING, OrderStatus.DELIVERED));

    private SalesStatuses() {
    }
}
