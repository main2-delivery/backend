package com.main2.delivery.common.log;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 고객 행동 로그 (#69). 메서드에 붙이면 UserActivityAspect가 기록
// 예) @UserActivity(type = ActivityType.STORE_VIEW, targetId = "#storeId")
//     @UserActivity(type = ActivityType.NONE, failType = ActivityType.PAYMENT_FAIL, targetId = "#orderId")
// 같은 클래스 안에서 자기 메서드를 부르면 프록시를 안 거쳐서 기록 안 됨 → 컨트롤러·이벤트 핸들러에 붙일 것
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface UserActivity {

    ActivityType type();                                  // 성공했을 때 남길 행동 (NONE이면 안 남김)

    ActivityType failType() default ActivityType.NONE;    // 예외가 났을 때 남길 행동

    String targetId() default "";                         // 대상 id SpEL. "#storeId", "#result.data().orderId()"

    String detail() default "";                           // 부가 정보 SpEL. "#keyword". 개인정보·비밀번호는 넣지 말 것

    String userId() default "";                           // 로그인 정보가 없는 곳(MQ 핸들러)의 사용자 id SpEL. "#event.userId()"

    String condition() default "";                        // 이 SpEL이 true일 때만 기록. 비면 항상. "#page == 0", "#event.eventType().name() == 'ORDER_REJECTED'"
}