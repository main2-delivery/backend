package com.main2.delivery.customer.repository.auth;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 살아 있는 리프레시 토큰 번호(jti) 목록
// 키: refresh:customer:{jti} → userId, 수명은 리프레시 토큰과 같음 (지나면 Redis가 알아서 지움)
// 번호마다 키를 따로 둬서 폰·PC 동시 로그인이 가능하고, 로그아웃하면 그 기기 것만 지움
@Repository
@RequiredArgsConstructor 
public class RefreshTokenRedisRepository {

    private static final String PREFIX = "refresh:customer:";

    private final StringRedisTemplate redis;

    public void save(String tokenId, Long userId, Duration ttl){
        redis.opsForValue().set(key(tokenId), userId.toString(), ttl);
    }

    // 재발급할 때 확인 (#32). 없으면 null = 로그아웃했거나 만료된 토큰
    public Long findUserId(String tokenId){
        String value = redis.opsForValue().get(key(tokenId));
        return value == null ? null : Long.valueOf(value);
    }

    // 번호를 꺼내면서 바로 지움 (Redis GETDEL, 한 번에 처리됨)
    // 같은 리프레시로 동시에 두 요청이 와도 한 요청만 userId를 받고, 나머지는 null
    public Long consume(String tokenId){
        String value = redis.opsForValue().getAndDelete(key(tokenId));
        return value == null ? null : Long.valueOf(value);
    }

    // 로그아웃, 재발급 때 폐기 (#32)
    public void delete(String tokenId){
        redis.delete(key(tokenId));
    }

    private String key(String tokenId){
        return PREFIX + tokenId;
    }
}
