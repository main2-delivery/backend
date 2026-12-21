package com.main2.delivery.customer.service.me;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.auth.CustomerMeResponse;
import com.main2.delivery.customer.dto.me.PasswordChangeRequest;
import com.main2.delivery.customer.dto.me.ProfileUpdateRequest;
import com.main2.delivery.customer.exception.MyPageErrorCode;
import com.main2.delivery.customer.repository.auth.RefreshTokenRedisRepository;
import com.main2.delivery.customer.repository.user.UserRepository;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;

import lombok.RequiredArgsConstructor;

// 마이 > 프로필 꾸미기(닉네임, 이모지), 비밀번호 변경
@Service
@RequiredArgsConstructor
public class MyProfileService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRedisRepository refreshTokenRepository;
    private final JwtTokenProvider jwtTokenProvider;

    @Transactional
    public CustomerMeResponse updateProfile(Long userId, ProfileUpdateRequest req){
        UserEntity user = find(userId);

        if(req.getNickname() != null){
            String nickname = req.getNickname().trim();
            if(nickname.length() < 2 || nickname.length() > 20){
                throw new BusinessException(MyPageErrorCode.NICKNAME_INVALID);
            }
            // 내 닉네임 그대로면 중복 검사 안함
            if(!nickname.equals(user.getNickname())){
                if(userRepository.existsByNickname(nickname)){
                    throw new BusinessException(AuthErrorCode.AUTH_NICKNAME_DUPLICATED);
                }
                user.setNickname(nickname);
            }
        }
        if(req.getProfileEmoji() != null){
            user.setProfileEmoji(req.getProfileEmoji().trim());
        }

        try{
            userRepository.saveAndFlush(user);  // 동시에 같은 닉네임으로 바꾸면 db unique에서 막힘
        }catch(DataIntegrityViolationException e){
            throw new BusinessException(AuthErrorCode.AUTH_NICKNAME_DUPLICATED);
        }
        return new CustomerMeResponse(user);    // 앱은 /auth/me와 같은 모양으로 받음
    }

    // 비밀번호 변경: 확인 -> 변경 -> 모든 리프레시 폐기 -> 이 기기만 새로 발급 
    @Transactional
    public IssuedTokens changePassword(Long userId, PasswordChangeRequest req){
        UserEntity user = find(userId);

        if(!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())){
            throw new BusinessException(MyPageErrorCode.PASSWORD_MISMATCH);
        }
        if(passwordEncoder.matches(req.getNewPassword(), user.getPasswordHash())){
            throw new BusinessException(MyPageErrorCode.PASSWORD_SAME_AS_CURRENT);
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));

        // 1) 다른 기기 포함 리프레시 전부 폐기 (access는 만료될 때까지 남음)
        refreshTokenRepository.revokeAll(userId);

        // 2) 바꾼 이 기기는 바로 새로 발급 (로그인과 같은 방식)
        String tokenId = UUID.randomUUID().toString();
        refreshTokenRepository.save(tokenId, userId, jwtTokenProvider.getRefreshTtl());
        return new IssuedTokens(
                userId,
                jwtTokenProvider.createAccessToken(userId),
                jwtTokenProvider.createRefreshToken(userId, tokenId));
    }

    private UserEntity find(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(MyPageErrorCode.USER_NOT_FOUND));
    }
}
