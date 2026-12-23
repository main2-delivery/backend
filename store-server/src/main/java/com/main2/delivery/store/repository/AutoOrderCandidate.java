package com.main2.delivery.store.repository;

import java.time.LocalDate;

// [목적] 자동 발주 판단에 필요한 재료 한 줄: 재고·안전재고·자동 발주 여부·기본 거래처·오고 있는 양 (DUDU-42)
//  autoOrder : 점주가 정한 값 (null = 기본). 기본은 레시피에 쓰이는 재료면 켜짐 (주문으로 줄어서 사용량을 알 수 있음)
//  incoming  : 확정·부분 입고 발주서에서 아직 안 들어온 양
public record AutoOrderCandidate(
    Long ingredientId,
    String name,
    String unit,
    long stock,
    long safetyStock,
    Boolean autoOrder,
    LocalDate createdOn,
    boolean inRecipe,
    Long supplierId,
    String supplierName,
    Integer leadTimeDays,
    Long packQty,
    String packName,
    long incoming
) {
    public boolean autoOrderOn(){
        return autoOrder != null ? autoOrder : inRecipe;
    }

    // 자동 발주가 켜져 있고, 초안을 만들 수 있는 재료 (기본 거래처가 있고 안전재고가 0보다 큼)
    public boolean ready(){
        return autoOrderOn() && supplierId != null && packQty != null && packQty > 0 && safetyStock > 0;
    }

    // 트리거: (재고 + 오고 있는 양) < 안전재고
    public boolean belowSafety(){
        return stock + incoming < safetyStock;
    }
}
