package com.main2.delivery.owner.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 행동 로그 한 페이지 (#53). 커서 방식: 다음 요청에 nextCursorTime·nextCursorId 를 cursorTime·cursorId 로 넘기면 그다음(더 오래된) 로그
// 커서가 두 개인 이유: 정렬이 (시각, log_id) 라서. 같은 밀리초에 여러 줄이면 log_id 로 가름
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityLogPageResponse {
    private List<ActivityLogResponse> logs;
    private LocalDateTime nextCursorTime;   // 이번 페이지 마지막 줄의 시각. 다음 페이지 없으면 null
    private Long nextCursorId;              // 이번 페이지 마지막 줄의 log_id. 다음 페이지 없으면 null
    private boolean hasNext;
}
