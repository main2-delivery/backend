package com.main2.delivery.store.service.purchaseorder;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// [목적] 발주서 상태. DB 에는 이름(DRAFT 등)으로 저장
@Getter
@RequiredArgsConstructor
public enum PurchaseOrderStatus {
    DRAFT("초안"),
    CONFIRMED("확정"),
    PARTIALLY_RECEIVED("부분 입고"),
    RECEIVED("입고 완료"),
    CANCELLED("취소");

    private final String label;

    // [목적] 품목 수정은 초안일 때만
    public boolean isEditable(){
        return this == DRAFT;
    }

    // [목적] 입고는 확정 후, 다 받기 전까지만
    public boolean canReceive(){
        return this == CONFIRMED || this == PARTIALLY_RECEIVED;
    }

    // [목적] 취소는 아직 하나도 받지 않았을 때만 (받은 게 있으면 재고·원장에 이미 반영돼서)
    public boolean canCancel(){
        return this == DRAFT || this == CONFIRMED;
    }
}
