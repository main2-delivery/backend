package com.main2.delivery.customer.dto.me;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 비밀번호 변경. 비밀번호가 들어 있으므로 이 객체를 통째로 로그에 남기지 않는다
@Getter
@Setter
@NoArgsConstructor
public class PasswordChangeRequest {
    @NotBlank(message = "지금 비밀번호를 입력해 주세요.")
    private String currentPassword;

    // 회원가입과 같은 규칙
    @NotBlank(message = "새 비밀번호를 입력해 주세요.")
    @Pattern(regexp = "(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S{8,64}",
             message = "비밀번호는 8~64자, 영문 소문자/숫자/특수문자를 각각 하나 이상 넣어 주세요.")
    private String newPassword;
}
