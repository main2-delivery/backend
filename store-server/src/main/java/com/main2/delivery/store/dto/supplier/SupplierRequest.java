package com.main2.delivery.store.dto.supplier;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// [목적] 거래처 등록·수정 (수정은 전체 교체). 이름만 필수, 나머지는 비워도 됨
public record SupplierRequest(
    @NotBlank(message = "거래처 이름은 필수입니다.")
    @Size(max = 50, message = "거래처 이름은 50자 이하입니다.")
    String name,

    @Size(max = 20, message = "전화번호는 20자 이하입니다.")
    @Pattern(regexp = "[0-9-]*", message = "전화번호는 숫자와 - 만 쓸 수 있습니다.")
    String phone,

    @Size(max = 30, message = "담당자 이름은 30자 이하입니다.")
    String managerName,

    @Size(max = 255, message = "메모는 255자 이하입니다.")
    String memo
) {
}
