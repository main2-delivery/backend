package com.main2.delivery.customer.repository.auth;

import java.time.Duration;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 살아 있는 리프레시 토큰 번호(jti) 목록
// 키: refresh:customer:{jti} → userId, 수명은 리프레시 토큰과 같음 (지나면 Redis가 알아서 지움)
// 번호마다 키를 따로 둬서 폰·PC 동시 로그인이 가능하고, 로그아웃하면 그 기기 것만 지움
// 사용자별 목록: refresh:customer:user:{userId} → jti Set (비밀번호 변경 시 모든 기기 로그아웃용)
@Repository
@RequiredArgsConstructor 
public class RefreshTokenRedisRepository {

    private static final String PREFIX = "refresh:customer:";
    private static final String USER_PREFIX = "refresh:customer:user:";

    private final StringRedisTemplate redis;

    // 저장할 때 사용자별 목록에도 넣고, 목록 수명을 새 토큰 수명으로 다시 걸기
    // (새 토큰이 가장 늦게 만료되므로 목록도 마지막 토큰과 같이 사라짐)
    public void save(String tokenId, Long userId, Duration ttl){
        redis.opsForValue().set(key(tokenId), userId.toString(), ttl);
        redis.opsForSet().add(userKey(userId), tokenId);
        redis.expire(userKey(userId), ttl);
    }

    // 번호를 꺼내면서 바로 지움 (Redis GETDEL, 한 번에 처리됨)
    // 같은 리프레시로 동시에 두 요청이 와도 한 요청만 userId를 받고, 나머지는 null
    // 꺼낸 번호는 사용자별 목록에서도 뺌 (죽은 jti가 쌓이지 않게)
    public Long consume(String tokenId){
        String value = redis.opsForValue().getAndDelete(key(tokenId));
        if(value == null){
            return null;
        }
        Long userId = Long.valueOf(value);
        redis.opsForSet().remove(userKey(userId), tokenId);
        return userId;
    }

    // 로그아웃 때 폐기 (재발급은 consume이 꺼내면서 지움). 사용자별 목록에서도 뺌
    public void delete(String tokenId){
        String value = redis.opsForValue().getAndDelete(key(tokenId));
        if(value != null){
            redis.opsForSet().remove(userKey(Long.valueOf(value)), tokenId);
        }
    }

    // 이 사용자의 리프레시 토큰 전부 폐기 (비밀번호 변경 → 다른 기기 로그아웃)
    // 현재 기기는 호출한 쪽에서 바로 새로 발급해야 함 (안 그러면 바꾼 사람도 튕김)
    public void revokeAll(Long userId){
        Set<String> tokenIds = redis.opsForSet().members(userKey(userId));
        if(tokenIds != null && !tokenIds.isEmpty()){
            redis.delete(tokenIds.stream().map(this::key).toList());
        }
        redis.delete(userKey(userId));
    }

    private String key(String tokenId){
        return PREFIX + tokenId;
    }

    private String userKey(Long userId){
        return USER_PREFIX + userId;
    }
}
