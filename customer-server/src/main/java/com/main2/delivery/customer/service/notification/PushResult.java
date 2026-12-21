package com.main2.delivery.customer.service.notification;

import java.util.List;

// 발송 결과를 담는 record
// 묶음 하나(최대 500개)의 결과에도 쓰고, 전체 합계에도 같은 모양으로 씀
public record PushResult(
        int success,                 // 성공한 기기 수
        int failure,                 // 실패한 기기 수
        List<String> expiredTokens,   // 앱 삭제·토큰 만료로 더 이상 못 받는 기기 토큰 (DB에서 지울 대상)
        List<String> retryTokens
) {

    // compact 생성자: record에서 값이 들어올 때 검사·가공하고 싶을 때 쓰는 문법
    // 괄호 없이 이름만 쓰고, 여기서 바꾼 값이 필드에 들어감
    public PushResult {
        // List.copyOf = 받은 리스트를 복사해서 "못 바꾸는 리스트"로 만듦
        // 밖에서 원래 리스트를 고쳐도 이 결과 안의 값은 안 바뀜 → record 전체가 진짜 불변이 됨
        expiredTokens = List.copyOf(expiredTokens);
        retryTokens = List.copyOf(retryTokens);
    }
}