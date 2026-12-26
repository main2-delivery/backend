package com.main2.delivery.owner.exception;

import com.main2.delivery.common.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// 업주 서버 에러 코드 (공통 코드는 common 의 CommonErrorCode 사용)
// 메시지는 화면에 그대로 보여 줄 문장: 존댓말 + 마침표 (docs/api-response.md 3장)
@Getter
@RequiredArgsConstructor
public enum OwnerErrorCode implements ErrorCode {

    OWNER_ROLE_REQUIRED(HttpStatus.FORBIDDEN, "업주 계정만 사용할 수 있습니다."),
    OWNER_NOT_FOUND(HttpStatus.NOT_FOUND, "업주 계정을 찾을 수 없습니다."),
    STORE_INVALID_NAME(HttpStatus.BAD_REQUEST, "가게 이름은 1~100자로 입력해 주세요."),
    STORE_INVALID_ADDRESS(HttpStatus.BAD_REQUEST, "주소는 1~255자로 입력해 주세요."),
    STORE_INVALID_PHONE(HttpStatus.BAD_REQUEST, "전화번호는 02-123-4567 형식으로 입력해 주세요."),
    STORE_INVALID_BUSINESS_NUMBER(HttpStatus.BAD_REQUEST, "사업자등록번호는 000-00-00000 형식입니다."),
    STORE_INVALID_AMOUNT(HttpStatus.BAD_REQUEST, "최소주문금액과 배달팁은 0원 이상이어야 합니다."),
    STORE_INVALID_DELIVERY_RADIUS(HttpStatus.BAD_REQUEST, "배달 반경은 1m 이상이어야 합니다."),
    STORE_INVALID_LOGO_URL(HttpStatus.BAD_REQUEST, "이미지 주소는 1000자까지 입력할 수 있습니다."),
    STORE_INVALID_BUSINESS_HOURS(HttpStatus.BAD_REQUEST, "여는 시간과 닫는 시간은 함께 입력해야 하고, 서로 달라야 합니다."),
    STORE_GEOCODING_FAILED(HttpStatus.BAD_REQUEST, "주소를 좌표로 바꿀 수 없습니다. 도로명 주소를 확인해 주세요."),
    STORE_CATEGORY_REQUIRED(HttpStatus.BAD_REQUEST, "가게 카테고리를 선택해 주세요."),
    STORE_CATEGORY_NOT_FOUND(HttpStatus.BAD_REQUEST, "없는 가게 카테고리입니다."),
    STORE_NOT_OWNER(HttpStatus.FORBIDDEN, "내 가게가 아닙니다."),
    STORE_NOT_FOUND(HttpStatus.NOT_FOUND, "가게를 찾을 수 없습니다."),
    STORE_INVALID_STATUS(HttpStatus.BAD_REQUEST, "영업 상태는 OPEN, PREPARING, PAUSED, CLOSED 중 하나입니다."),
    STORE_OPEN_REQUIREMENTS_NOT_MET(HttpStatus.BAD_REQUEST, "영업시간을 먼저 입력해야 영업을 시작할 수 있습니다."),
    STORE_INVALID_NOTICE(HttpStatus.BAD_REQUEST, "가게 소개는 500자, 가게 알림은 1,000자까지 입력할 수 있습니다."),
    STORE_INVALID_CLOSURE(HttpStatus.BAD_REQUEST, "휴무 기간과 사유를 확인해 주세요. 끝나는 시각은 시작·지금보다 뒤, 기간은 최대 30일, 사유는 1~200자입니다."),
    STORE_CLOSURE_OVERLAP(HttpStatus.CONFLICT, "이미 잡힌 휴무와 기간이 겹칩니다."),
    STORE_CLOSURE_NOT_FOUND(HttpStatus.NOT_FOUND, "휴무 일정을 찾을 수 없습니다."),
    STORE_CLOSURE_ALREADY_ENDED(HttpStatus.BAD_REQUEST, "이미 끝난 휴무입니다."),

    MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "메뉴를 찾을 수 없습니다."),

    REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "리뷰를 찾을 수 없습니다."),

    IMAGE_EMPTY(HttpStatus.BAD_REQUEST, "업로드할 이미지 파일을 넣어 주세요."),
    IMAGE_INVALID_TYPE(HttpStatus.BAD_REQUEST, "jpg, png, webp, gif 이미지만 올릴 수 있습니다."),
    IMAGE_TOO_LARGE(HttpStatus.BAD_REQUEST, "이미지는 5MB까지 올릴 수 있습니다."),
    IMAGE_SAVE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "이미지를 저장하지 못했습니다. 잠시 후 다시 시도해 주세요."),

    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    ORDER_NOT_OWNER(HttpStatus.FORBIDDEN, "내 가게 주문이 아닙니다."),
    ORDER_INVALID_TRANSITION(HttpStatus.CONFLICT, "지금 주문 상태에서는 할 수 없는 처리입니다."),
    ORDER_CONCURRENT_UPDATE(HttpStatus.CONFLICT, "주문 상태가 방금 바뀌었습니다. 다시 확인해 주세요."),
    ORDER_INVALID_COOKING_MINUTES(HttpStatus.BAD_REQUEST, "조리 예상 시간은 5~120분으로 입력해 주세요."),
    ORDER_INVALID_REJECT_REASON(HttpStatus.BAD_REQUEST, "거절 사유를 1~255자로 입력해 주세요."),
    ORDER_INVALID_PERIOD(HttpStatus.BAD_REQUEST, "조회 기간은 시작일이 종료일보다 늦을 수 없고, 최대 31일입니다."),
    ORDER_INVALID_STATUS(HttpStatus.BAD_REQUEST, "주문 상태는 PENDING, ACCEPTED, COOKING, COOKED, DELIVERING, DELIVERED, REJECTED, CANCELED 중 하나입니다."),
    ORDER_INVALID_PAGE(HttpStatus.BAD_REQUEST, "page는 0 이상, size는 1~50으로 입력해 주세요."),

    SALES_INVALID_PERIOD(HttpStatus.BAD_REQUEST, "조회 기간은 시작일이 종료일보다 늦을 수 없고, 최대 366일입니다."),
    SALES_INVALID_UNIT(HttpStatus.BAD_REQUEST, "단위는 day, week, month 중 하나입니다."),
    SALES_INVALID_LIMIT(HttpStatus.BAD_REQUEST, "limit은 1~50으로 입력해 주세요."),
    SIMULATION_INVALID_SPEED(HttpStatus.BAD_REQUEST, "배속은 1~60 사이로 입력해 주세요."),
    SIMULATION_COOKING_IN_PROGRESS(HttpStatus.CONFLICT, "조리 중인 주문이 있어 배속을 바꿀 수 없습니다. 조리가 끝난 뒤 바꿔 주세요."),
    KITCHEN_INVALID_MODE(HttpStatus.BAD_REQUEST, "mode 는 MANUAL, AUTO, BUSY 중 하나로 보내 주세요."),
    COOKING_INVALID_SOURCE(HttpStatus.BAD_REQUEST, "source 는 REAL, DEMO 중 하나로 보내 주세요."),
    COOKING_RETRAIN_NOT_ENOUGH(HttpStatus.BAD_REQUEST, "마지막 재학습 이후 조리 완료 주문이 부족합니다. (15건 이상 필요)"),
    COOKING_RETRAIN_RUNNING(HttpStatus.CONFLICT, "다른 재학습이 진행 중입니다. 잠시 후 다시 시도해 주세요."),
    COOKING_RETRAIN_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "조리 예측 서버에서 재학습하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    COOKING_SIMULATION_NO_CATEGORY(HttpStatus.BAD_REQUEST, "업종이 정해지지 않은 가게는 조리 시간을 예측할 수 없습니다."),
    COOKING_STORE_RETRAIN_NOT_ENOUGH(HttpStatus.BAD_REQUEST, "이 매장에서 직접 접수하고 조리 완료한 주문이 마지막 학습 이후 30건 이상 필요합니다."),
    COOKING_DEMO_INVALID_SHIFT(HttpStatus.BAD_REQUEST, "가게 차이는 -10 ~ 15분 사이로 보내 주세요."),
    DELIVERY_SERVER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "배달 서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    MONITORING_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "모니터링 서버에 연결할 수 없습니다."),
    CHURN_RUNNING(HttpStatus.CONFLICT, "이탈 예측이 이미 진행 중입니다. 잠시 후 다시 확인해 주세요."),
    CHURN_NOT_ENOUGH_DATA(HttpStatus.BAD_REQUEST, "이탈 예측에 쓸 행동 로그가 부족합니다."),
    CHURN_RUN_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "이탈 예측 서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    INSIGHT_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "인사이트를 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;
}
