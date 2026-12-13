package com.main2.delivery.customer.dto.search;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;

// 자동완성 응답 { "suggestions": ["치킨", "치즈돈까스"] }
@Getter
@AllArgsConstructor
public class SuggestResponse {
    private List<String> suggestions;
}