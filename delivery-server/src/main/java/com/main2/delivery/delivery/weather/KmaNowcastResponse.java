package com.main2.delivery.delivery.weather;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;
import lombok.NoArgsConstructor;

// 기상청 초단기실황(getUltraSrtNcst) 응답 (#127). JSON 모양 그대로
// { response: { header: { resultCode, resultMsg }, body: { items: { item: [ { category, obsrValue }, ... ] } } } }
// 쓰는 항목: PTY(강수 형태 코드), RN1(1시간 강수량 mm). 나머지(T1H 기온 등)는 받기만 함
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class KmaNowcastResponse {
    private Response response;

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        private Header header;
        private Body body;
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Header {
        private String resultCode;   // "00"이면 정상
        private String resultMsg;
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Body {
        private Items items;
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Items {
        private List<Item> item = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {
        private String category;    // PTY, RN1, T1H ...
        private String obsrValue;   // 관측값 (문자열로 옴)
    }

    // 정상 응답이면 항목 목록, 아니면 빈 목록
    public List<Item> items() {
        if (response == null || response.getHeader() == null || !"00".equals(response.getHeader().getResultCode())
                || response.getBody() == null || response.getBody().getItems() == null) {
            return List.of();
        }
        return response.getBody().getItems().getItem();
    }

    // 실패 이유 (로그용)
    public String resultMessage() {
        if (response == null || response.getHeader() == null) {
            return "응답 없음";
        }
        return response.getHeader().getResultCode() + " " + response.getHeader().getResultMsg();
    }
}
