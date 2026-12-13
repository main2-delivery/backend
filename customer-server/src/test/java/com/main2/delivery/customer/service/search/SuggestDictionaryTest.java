package com.main2.delivery.customer.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SuggestDictionaryTest {

    SuggestDictionary dictionary = new SuggestDictionary(null, null);   // DB 없이 build 로 직접 채움

    @BeforeEach
    void setUp() {
        dictionary.build(List.of(
                new SuggestWord("치킨", 500),
                new SuggestWord("치킨마요", 80),
                new SuggestWord("치즈돈까스", 30),
                new SuggestWord("피자", 300)));
    }

    @Test
    @DisplayName("입력한 글자로 시작하는 이름을 많이 쓰이는 순으로")
    void prefix() {
        assertThat(dictionary.suggest("치")).containsExactly("치킨", "치킨마요", "치즈돈까스");
        assertThat(dictionary.suggest("피")).containsExactly("피자");
    }

    @Test
    @DisplayName("치다 만 글자(칰)도 이어서 찾음")
    void halfTyped() {
        assertThat(dictionary.suggest("칰")).containsExactly("치킨", "치킨마요");
    }

    @Test
    @DisplayName("초성만 입력해도 찾음")
    void chosung() {
        assertThat(dictionary.suggest("ㅊㅋ")).containsExactly("치킨", "치킨마요");
        assertThat(dictionary.suggest("ㅍㅈ")).containsExactly("피자");
    }

    @Test
    @DisplayName("없는 앞부분이면 빈 목록")
    void none() {
        assertThat(dictionary.suggest("짜")).isEmpty();
        assertThat(dictionary.suggest(" ")).isEmpty();
    }
}