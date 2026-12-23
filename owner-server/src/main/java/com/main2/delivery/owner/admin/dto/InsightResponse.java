package com.main2.delivery.owner.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.main2.delivery.owner.client.InsightMlClient;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관리자 대시보드 인사이트 카드 (DUDU-131): 오늘 할 일 3가지
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InsightResponse {
    private List<Action> actions;
    private String source;                 // llm / rules (LLM 실패 시 규칙 문구)
    private String model;                  // LLM 모델 이름 (규칙이면 null)
    private String fallbackReason;         // 규칙으로 바뀐 이유
    private String period;                 // "2026-12-23 (어제와 비교)"
    private LocalDateTime generatedAt;

    public static InsightResponse from(InsightMlClient.Result result, String period, LocalDateTime generatedAt) {
        List<Action> actions = result.actions().stream()
                .map(a -> new Action(a.title(), a.evidence(), a.action()))
                .toList();
        return InsightResponse.builder()
                .actions(actions)
                .source(result.source())
                .model(result.model())
                .fallbackReason(result.fallbackReason())
                .period(period)
                .generatedAt(generatedAt)
                .build();
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Action {
        private String title;
        private String evidence;           // 근거 숫자
        private String action;             // 운영자가 할 일
    }
}
