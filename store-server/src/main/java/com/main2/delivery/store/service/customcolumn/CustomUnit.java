package com.main2.delivery.store.service.customcolumn;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter 
@RequiredArgsConstructor 
public enum CustomUnit {
    WON("원"),
    PERCENT("%"),
    CELSIUS("℃"),
    DAY("일"),
    HOUR("시간"),
    G("g"),
    KG("kg"),
    ML("ml"),
    L("L"),
    EA("개"),
    BOX("박스"),
    BAG("봉");

    private final String label;
}
