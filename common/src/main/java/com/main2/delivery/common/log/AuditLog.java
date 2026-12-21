package com.main2.delivery.common.log;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 감사 로그 (#69): 누가·언제·무엇을 바꿨나. 성공·실패 모두 바로 저장
// 예) @AuditLog(action = "MENU_PRICE_CHANGE", targetType = "MENU", targetId = "#menuId", storeId = "#storeId", detail = "#request")
// 1차는 변경 전 값 없이 요청값(변경 후)과 결과만
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditLog {

    String action();                      // MENU_PRICE_CHANGE, STORE_STATUS_CHANGE, ORDER_ACCEPT ...

    String targetType();                  // MENU, STORE, ORDER ...

    String targetId() default "";         // SpEL

    String storeId() default "";          // SpEL. 업주가 자기 가게 로그만 보게 할 때 기준

    String detail() default "";           // 변경 내용 SpEL. 비밀번호·토큰·결제 정보가 든 객체는 넣지 말 것
}