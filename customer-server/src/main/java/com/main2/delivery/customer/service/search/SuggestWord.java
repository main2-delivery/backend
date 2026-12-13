package com.main2.delivery.customer.service.search;

import com.main2.delivery.customer.util.HangulUtils;

import lombok.Getter;

// 자동완성 사전의 단어 하나. 비교용 자모·초성을 미리 만들어 둠
@Getter
public class SuggestWord {
    private final String name;      // 화면에 보여 줄 원래 이름
    private final long count;       // 이 이름을 쓰는 가게·메뉴 수
    private final String jamo;      // 공백 뺀 이름을 자모로 푼 것
    private final String chosung;   // 공백 뺀 이름의 초성

    public SuggestWord(String name, long count) {
        this.name = name;
        this.count = count;
        String normalized = HangulUtils.normalize(name);
        this.jamo = HangulUtils.decompose(normalized);
        this.chosung = HangulUtils.chosung(normalized);
    }
}   