package com.main2.delivery.store.exception;

import com.main2.delivery.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// 매장 관리 서버 에러 코드 (공통 코드는 common 의 CommonErrorCode 사용)
@Getter
@RequiredArgsConstructor
public enum StoreErrorCode implements ErrorCode {

    OWNER_ROLE_REQUIRED(HttpStatus.FORBIDDEN, "업주 계정만 사용할 수 있습니다."),
    STORE_NOT_OWNER(HttpStatus.FORBIDDEN, "내 가게가 아닙니다."),
    TENANT_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 매장 관리 시스템에 가입한 가게입니다."),
    TENANT_MIGRATION_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "매장 데이터 공간을 만들지 못했습니다. 잠시 후 다시 시도해 주세요."),
    TENANT_NOT_FOUND(HttpStatus.NOT_FOUND, "매장 관리 시스템에 가입하지 않은 가게입니다."),
    // [목적] owner-server 에 물어보지 못함(꺼짐·느림·키 오류). "주인 아님"이 아니라 "확인 못 함" → 503
    STORE_OWNER_CHECK_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "가게 정보를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    // [목적] 같은 매장에 같은 이름 재료를 또 등록 (ingredient 표 uk_ingredient_name 위반) → 409
    INGREDIENT_ALREADY_EXISTS(HttpStatus.CONFLICT, "같은 이름의 재료가 이미 있습니다."),
    // [목적] 없는 재료이거나 이미 삭제된 재료를 수정 삭제하려함 -> 404
    INGREDIENT_NOT_FOUND(HttpStatus.NOT_FOUND , "재료를 찾을수 없습니다."),
    CUSTOM_COLUMN_ALREADY_EXISTS(HttpStatus.CONFLICT, "같은 이름의 항목이 이미 있습니다"),
    CUSTOM_COLUMN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "항목은 최대 20개까지 추가할 수 있습니다."),
    CUSTOM_COLUMN_UNIT_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "단위는 숫자 항목에만 지정할 수 있습니다."),
    // [목적] 정의는 저장했는데 ALTER(컬럼 추가)가 실패함 → 정의를 되돌리고 500
    CUSTOM_COLUMN_CREATE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "항목을 추가하지 못했습니다. 잠시후 다시 시도해주세요."),
    // [목적] 재료 등록, 수정 요청의 customValues에 이 매장에 없는 항목 번호가 있음 -> 400
    CUSTOM_VALUE_UNKNOWN_COLUMN(HttpStatus.BAD_REQUEST, "없는 항목입니다."),
    // [목적] 항목 타입에 맞지 않는 값 -> 400
    CUSTOM_VALUE_INVALID(HttpStatus.BAD_REQUEST, "항목 값이 형식에 맞지 않습니다."),
    // [목적] 없는 항목 번호를 삭제하려 함 (이미 삭제했거나 다른 매장 번호) → 404
    CUSTOM_COLUMN_NOT_FOUND(HttpStatus.NOT_FOUND, "항목을 찾을 수 없습니다."),
    // [목적] 정의는 지웠는데 DROP(컬럼 삭제)이 실패함 → 정의를 다시 넣고 500
    CUSTOM_COLUMN_DELETE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "항목을 삭제하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    // [목적] 없는 거래처이거나 이미 삭제된 거래처 → 404
    SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND, "거래처를 찾을 수 없습니다."),
    // [목적] 사용 중인 거래처와 이름이 겹침 (uk_supplier_active_name) → 409
    SUPPLIER_ALREADY_EXISTS(HttpStatus.CONFLICT, "같은 이름의 거래처가 이미 있습니다."),
    // [목적] 없는 재료-거래처 연결 → 404
    INGREDIENT_SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND, "재료-거래처 연결을 찾을 수 없습니다."),
    // [목적] 이 재료는 이미 이 거래처와 연결돼 있음 (uk_ingredient_supplier) → 409
    INGREDIENT_SUPPLIER_ALREADY_EXISTS(HttpStatus.CONFLICT, "이 재료는 이미 이 거래처와 연결돼 있습니다."),
    // [목적] 없는 입고 번호 → 404
    INBOUND_NOT_FOUND(HttpStatus.NOT_FOUND, "입고 기록을 찾을 수 없습니다."),
    // [목적] 한 번의 입고·발주에 같은 재료가 두 줄 → 400 (한 줄로 합쳐서 보내야 함)
    ITEM_INGREDIENT_DUPLICATED(HttpStatus.BAD_REQUEST, "같은 재료가 두 번 들어 있습니다."),
    // [목적] 없는 발주서 → 404
    PURCHASE_ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "발주서를 찾을 수 없습니다."),
    // [목적] 지금 상태에서 할 수 없는 일 (확정된 발주서 수정, 입고가 시작된 발주서 취소 등) → 409
    PURCHASE_ORDER_INVALID_STATUS(HttpStatus.CONFLICT, "지금 발주서 상태에서는 할 수 없습니다."),
    // [목적] 발주 품목 재료가 그 거래처와 연결돼 있지 않음 (포장·가격을 알 수 없음) → 400
    PURCHASE_ORDER_ITEM_NOT_SUPPLIED(HttpStatus.BAD_REQUEST, "이 거래처에서 사는 재료가 아닙니다."),
    // [목적] 입고 요청의 품목 번호가 이 발주서의 품목이 아님 → 400
    PURCHASE_ORDER_ITEM_MISMATCH(HttpStatus.BAD_REQUEST, "이 발주서의 품목이 아닙니다."),
    // [목적] owner-server 에서 메뉴 목록을 받지 못함(꺼짐·느림·키 오류) → 503
    MENU_SYNC_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "메뉴를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요."),
    // [목적] 없는 메뉴이거나 삭제된 메뉴의 레시피 → 404
    MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "메뉴를 찾을 수 없습니다."),
    // [목적] 없는 보정 제안 번호 → 404
    CORRECTION_NOT_FOUND(HttpStatus.NOT_FOUND, "보정 제안을 찾을 수 없습니다."),
    // [목적] 이미 반영했거나 넘긴 제안, 새 계산으로 바뀐 제안 → 409
    CORRECTION_NOT_PENDING(HttpStatus.CONFLICT, "이미 처리된 보정 제안입니다."),
    // [목적] 제안 뒤에 레시피가 바뀜 (점주가 직접 수정 등) → 409. 다음 실사 때 새 기준으로 다시 계산
    CORRECTION_STALE(HttpStatus.CONFLICT, "그사이 레시피가 바뀌었습니다. 다음 실사 후 다시 제안해 드릴게요."),
    // [목적] 삭제 안 된 메뉴의 레시피에 쓰이는 재료를 삭제하려 함 → 409 (레시피에서 먼저 빼야 함)
    INGREDIENT_IN_RECIPE(HttpStatus.CONFLICT, "레시피에서 쓰는 재료는 삭제할 수 없습니다."),
    // [목적] 자동 발주 (DUDU-42)
    AUTO_ORDER_DISABLED(HttpStatus.BAD_REQUEST, "자동 발주가 꺼져 있습니다. 먼저 켜 주세요."),
    AUTO_ORDER_PLAN_NOT_FOUND(HttpStatus.NOT_FOUND, "자동 발주로 만든 발주서가 아닙니다."),

    // 멱등 키 (Idempotency-Key)
    IDEMPOTENCY_KEY_INVALID(HttpStatus.BAD_REQUEST, "요청 번호 형식이 잘못됐습니다."),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT, "같은 요청 번호로 다른 작업이 이미 처리됐습니다.");

    private final HttpStatus status;
    private final String message;
}