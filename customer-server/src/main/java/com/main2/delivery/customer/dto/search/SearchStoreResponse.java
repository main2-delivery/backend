package com.main2.delivery.customer.dto.search;

import java.util.List;

import com.main2.delivery.customer.dto.store.StoreListResponse;

import lombok.AllArgsConstructor;
import lombok.Getter;

// 검색 결과 가게 하나: 가게 목록과 같은 정보 + 일치한 메뉴
@Getter
@AllArgsConstructor
public class SearchStoreResponse {
    private StoreListResponse store;
    private List<String> matchedMenus;   // 검색어와 일치한 메뉴 이름 (최대 3개)
    private boolean nameMatched;         // 가게 이름이 일치했는지
}