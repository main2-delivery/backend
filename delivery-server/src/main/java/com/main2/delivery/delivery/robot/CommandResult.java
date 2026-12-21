package com.main2.delivery.delivery.robot;

import com.main2.delivery.core.entity.DispatchResult;
import com.main2.delivery.core.entity.RejectReason;

// 로봇이 배차 명령에 답한 결과 (#111). 서버 안에서만 주고받는 값이라 record
public record CommandResult(boolean accepted, RejectReason reason) {

    public static CommandResult accept() {
        return new CommandResult(true, null);
    }

    public static CommandResult reject(RejectReason reason) {
        return new CommandResult(false, reason);
    }

    // 이력 테이블에 남길 결과
    public DispatchResult result() {
        return accepted ? DispatchResult.ACCEPTED : DispatchResult.REJECTED;
    }
}