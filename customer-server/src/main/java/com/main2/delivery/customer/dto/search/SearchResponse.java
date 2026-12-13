package com.main2.delivery.customer.dto.search;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;

// 검색 응답
@Getter
@AllArgsConstructor
public class SearchResponse {
    private String query;                    // 입력한 검색어
    private String correctedQuery;           // 오타 보정한 검색어 (보정 안 했으면 null)
    private int totalCount;                  // 전체 결과 가게 수
    private List<SearchStoreResponse> stores;
}