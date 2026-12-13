package com.main2.delivery.customer.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HangulUtilsTest {

    @Test
    @DisplayName("자모 분해·초성·공백 제거")
    void decomposeAndChosung() {
        assertThat(HangulUtils.decompose("치킨")).isEqualTo("ㅊㅣㅋㅣㄴ");
        assertThat(HangulUtils.decompose("떡볶이")).isEqualTo("ㄸㅓㄱㅂㅗㄲㅇㅣ");
        assertThat(HangulUtils.chosung("교촌치킨")).isEqualTo("ㄱㅊㅊㅋ");
        assertThat(HangulUtils.normalize(" BHC 치킨 ")).isEqualTo("bhc치킨");
    }

    @Test
    @DisplayName("자음만 입력했는지")
    void chosungOnly() {
        assertThat(HangulUtils.isChosungOnly("ㅊㅋ")).isTrue();
        assertThat(HangulUtils.isChosungOnly("치킨")).isFalse();
        assertThat(HangulUtils.isChosungOnly("ㅊ킨")).isFalse();
        assertThat(HangulUtils.isChosungOnly("")).isFalse();
    }

    @Test
    @DisplayName("치킹 → 치킨 은 자모 편집거리 1, 치다 만 '칰' 은 '치킨'의 앞부분")
    void editDistanceAndPrefix() {
        assertThat(HangulUtils.editDistance(HangulUtils.decompose("치킹"), HangulUtils.decompose("치킨"))).isEqualTo(1);
        assertThat(HangulUtils.editDistance(HangulUtils.decompose("떡복이"), HangulUtils.decompose("떡볶이"))).isEqualTo(1);
        assertThat(HangulUtils.decompose("치킨")).startsWith(HangulUtils.decompose("칰"));
    }
}