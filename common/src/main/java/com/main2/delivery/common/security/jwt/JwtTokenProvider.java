package com.main2.delivery.common.security.jwt;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.Clock;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;

import com.main2.delivery.common.type.Role;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import lombok.Getter;

// JWT 만들기·검사 (HS256). 서버마다 키가 달라서 고객 토큰은 업주 서버에서 서명 검사부터 실패한다
// 내용: sub(id), role, typ(access/refresh), iat, exp (+ 리프레시는 jti: Redis와 맞춰 볼 번호)

@Getter 
public class JwtTokenProvider {

    public static final String ROLE_CLAIM = "role";
    public static final String TYPE_CLAIM = "typ";
    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    private static final int MIN_SECRET_BYTES = 32;     // HS256은 256비트(32바이트) 이상 키가 필요

    private final Role role;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    @Getter(lombok.AccessLevel.NONE)
    private final JwtEncoder encoder;

    @Getter(lombok.AccessLevel.NONE)
    private final JwtDecoder decoder;

    @Getter(lombok.AccessLevel.NONE)
    private final Clock clock; 

    public JwtTokenProvider(String secret, Role role, Duration accessTtl, Duration refreshTtl){
        this(secret, role, accessTtl, refreshTtl, Clock.systemUTC());
    }
    
    JwtTokenProvider(String secret, Role role, Duration accessTtl, Duration refreshTtl, Clock clock){
        byte[] bytes = (secret == null) ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);

        if(bytes.length < MIN_SECRET_BYTES){
            // 키를 빼먹은 채로 서버가 뜨지 않게 시작할 때 바로 실패
            throw new IllegalStateException("JWT 서명 키는 32바이트 이상이어야 합니다.");
        }
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder
                .withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        this.role = role;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.clock = clock;
    }

    // 엑세스 토큰 (요청마다 쿠키로 들어옴)
    public String createAccessToken(Long id){
        return create(id, ACCESS, accessTtl, null);
    }

    // 리프레시 토큰 (재발급 주소로만 들어옴), tokenId는 Redis에 저장해 대조,폐기
    public String createRefreshToken(Long id, String tokenId){
        return create(id, REFRESH, refreshTtl, tokenId);
    }

    // 서명,만료를 검사하고 내용을 꺼냄. 실패하면 JwtException
    public Jwt decode(String token){
        return decoder.decode(token);
    }

    private String create(Long id, String type, Duration ttl, String tokenId){
        Instant now = Instant.now(clock);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(String.valueOf(id))
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim(ROLE_CLAIM, role.name())
                .claim(TYPE_CLAIM, type);
        if(tokenId != null){
            claims.id(tokenId);
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
