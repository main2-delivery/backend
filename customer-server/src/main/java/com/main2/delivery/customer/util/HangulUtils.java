package com.main2.delivery.customer.util;

// 한글 자모 분해·초성·편집거리 (DUDU-40, 라이브러리 없이 직접 구현)
// 완성형 한글(가~힣)은 (초성 x 21 + 중성) x 28 + 종성 + '가' 로 만들어져 있어서 거꾸로 나누면 자모가 나옴
public class HangulUtils {

    private static final char[] CHO = {
            'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
            'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ' };
    private static final char[] JUNG = {
            'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ',
            'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ' };
    private static final char[] JONG = {
            ' ', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ',
            'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ', 'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ',
            'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ' };

    private HangulUtils() {
    }

    // 공백 제거 + 영어 소문자 ("BHC 치킨" → "bhc치킨")
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    // 자모로 풀기 ("치킨" → "ㅊㅣㅋㅣㄴ"). 한글이 아니면 그대로
    public static String decompose(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isSyllable(c)) {
                int code = c - '가';
                sb.append(CHO[code / 588]);          // 588 = 중성 21 x 종성 28
                sb.append(JUNG[(code % 588) / 28]);
                int jong = code % 28;
                if (jong > 0) {                      // 0 이면 받침 없음
                    sb.append(JONG[jong]);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // 초성만 ("교촌치킨" → "ㄱㅊㅊㅋ"). 한글이 아니면 그대로
    public static String chosung(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isSyllable(c)) {
                sb.append(CHO[(c - '가') / 588]);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // 자음만 입력했는지 ("ㅊㅋ" → true)
    public static boolean isChosungOnly(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 'ㄱ' || c > 'ㅎ') {
                return false;
            }
        }
        return true;
    }

    // 편집거리: a 를 b 로 바꾸는 데 필요한 최소 글자 수정 횟수 (넣기·빼기·바꾸기)
    public static int editDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            dp[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int replace = dp[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                int delete = dp[i - 1][j] + 1;
                int insert = dp[i][j - 1] + 1;
                dp[i][j] = Math.min(replace, Math.min(delete, insert));
            }
        }
        return dp[a.length()][b.length()];
    }

    private static boolean isSyllable(char c) {
        return c >= '가' && c <= '힣';
    }
}