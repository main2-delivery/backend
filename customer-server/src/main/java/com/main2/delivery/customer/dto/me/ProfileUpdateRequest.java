package com.main2.delivery.customer.dto.me;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 프로필 꾸미기: 바꿀 것만 보냄 (null은 그대로)
@Getter
@Setter
@NoArgsConstructor
public class ProfileUpdateRequest {
    @Size(max = 20, message = "닉네임은 2~20자에요.")   // 최소 길이는 공백을 뺀 뒤 서비스에서 확인
    private String nickname;

    @Size(min = 1, max = 16, message = "프로필 이모지가 올바르지 않아요.")
    private String profileEmoji;
}
