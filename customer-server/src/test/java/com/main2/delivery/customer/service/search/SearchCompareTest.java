package com.main2.delivery.customer.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.main2.delivery.customer.dto.search.SearchResponse;

// LIKE 전체 검색 vs 이번 검색·자동완성: 응답 시간과 찾은 개수 비교 (DUDU-40)
// 진짜 DB(가게 약 1.1만, 메뉴 약 24만)로 돌림. CI에는 MySQL이 없어서 건너뜀
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class SearchCompareTest {

    static final int ROUNDS = 10;

    @Autowired SearchService searchService;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("LIKE '%검색어%' (전국, 초성·오타 못 찾음) vs 배달 가능 가게 안 검색·자동완성")
    void compareWithLike() {
        // 기본 주소가 있는 고객 한 명 (시연 데이터의 test01 등)
        Long userId = jdbcTemplate.queryForObject(
                "select user_id from user_address where is_default = true order by user_id limit 1", Long.class);
        String[] queries = { "치킨", "피자", "떡볶이", "ㅊㅋ", "치킹" };
        for (String q : queries) {
            long likeNanos = 0;
            long searchNanos = 0;
            long suggestNanos = 0;
            int likeCount = 0;
            int searchCount = 0;
            List<String> suggestions = null;
            for (int i = 0; i < ROUNDS; i++) {
                long start = System.nanoTime();
                Integer count = jdbcTemplate.queryForObject(
                        "select count(distinct store_id) from menu where menu_name like ? and is_hidden = false and is_deleted = false",
                        Integer.class, "%" + q + "%");
                likeNanos += System.nanoTime() - start;
                likeCount = count == null ? 0 : count;

                start = System.nanoTime();
                SearchResponse result = searchService.search(userId, q, 0, 20);
                searchNanos += System.nanoTime() - start;
                searchCount = result.getTotalCount();

                start = System.nanoTime();
                suggestions = searchService.suggest(userId, q);
                suggestNanos += System.nanoTime() - start;
            }
            System.out.printf("[40] '%s' LIKE(전국 메뉴): %.1fms %d곳 / 검색(배달 가능): %.1fms %d곳 / 자동완성: %.1fms %s%n",
                    q, likeNanos / ROUNDS / 1_000_000.0, likeCount,
                    searchNanos / ROUNDS / 1_000_000.0, searchCount,
                    suggestNanos / ROUNDS / 1_000_000.0, suggestions);
        }
        assertThat(userId).isNotNull();
    }
}