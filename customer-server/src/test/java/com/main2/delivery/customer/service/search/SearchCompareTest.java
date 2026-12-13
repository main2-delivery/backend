package com.main2.delivery.customer.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

// LIKE 전체 검색 vs 자동완성 사전: 응답 시간과 찾은 개수 비교 (DUDU-40)
// 진짜 DB(메뉴 약 24만 개)로 돌림. CI에는 MySQL이 없어서 건너뜀
@SpringBootTest
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
class SearchCompareTest {

    static final int ROUNDS = 20;

    @Autowired SuggestDictionary dictionary;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("LIKE '%검색어%' 와 메모리 사전 비교 (초성·치다 만 글자는 LIKE 로 못 찾음)")
    void compareWithLike() {
        dictionary.rebuild();
        String[] queries = { "치", "치킨", "떡볶", "칰", "ㅊㅋ" };
        for (String q : queries) {
            long likeNanos = 0;
            long dictNanos = 0;
            int likeCount = 0;
            int dictCount = 0;
            for (int i = 0; i < ROUNDS; i++) {
                long start = System.nanoTime();
                List<String> like = jdbcTemplate.queryForList(
                        "select menu_name from menu where menu_name like ? and is_hidden = false and is_deleted = false "
                                + "group by menu_name order by count(*) desc limit 10", String.class, "%" + q + "%");
                likeNanos += System.nanoTime() - start;
                likeCount = like.size();

                start = System.nanoTime();
                List<String> mine = dictionary.suggest(q);
                dictNanos += System.nanoTime() - start;
                dictCount = mine.size();
            }
            System.out.printf("[40] '%s' LIKE: %.2fms %d개 / 사전: %.3fms %d개%n",
                    q, likeNanos / ROUNDS / 1_000_000.0, likeCount, dictNanos / ROUNDS / 1_000_000.0, dictCount);
        }
        assertThat(dictionary.suggest("ㅊㅋ")).isNotEmpty();
    }
}