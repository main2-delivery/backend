package com.main2.delivery.customer.dto.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 로그인은 빈 값만 막음. 비밀번호 규칙은 검사하지 않음 (틀린 이유를 알려 주지 않으려고)
@Getter 
@Setter 
@NoArgsConstructor 
public class CustomerLoginRequest {

    @NotBlank 
    private String loginId;

    @NotBlank 
    private String password;
}
