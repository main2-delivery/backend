package com.main2.delivery.customer.repository.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.customer.dto.store.MenuResponse;

import tools.jackson.databind.json.JsonMapper;

/**
 * 메뉴판 캐시 저장소 단위 테스트 (DUDU-63).
 * Redis는 가짜(@Mock), JSON 변환은 진짜 JsonMapper를 써서
 * "저장한 글자를 다시 읽으면 같은 메뉴판이 나오는지"와 "Redis가 죽어도 예외 없이 넘어가는지"를 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class MenuBoardCacheRepositoryTest {

    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;

    MenuBoardCacheSwitch cacheSwitch;
    MenuBoardCacheRepository cache;

    @BeforeEach
    void setUp() {
        cacheSwitch = new MenuBoardCacheSwitch();
        cache = new MenuBoardCacheRepository(redis, JsonMapper.builder().build(), cacheSwitch);
    }

    private MenuResponse menuResponse(Long menuId, String name, int price, boolean soldOut) {
        MenuEntity menu = MenuEntity.builder()
                .menuName(name)
                .description(name + " 설명")
                .price(price)
                .imageUrl("/images/menu/" + menuId + ".jpg")
                .build();
        ReflectionTestUtils.setField(menu, "id", menuId);
        menu.setSoldOut(soldOut);
        return new MenuResponse(menu);
    }

    @Test
    @DisplayName("저장한 메뉴판을 다시 읽으면 내용이 그대로 나온다 (키 menu-board:{가게번호}, 10분)")
    void saveThenFind() {
        given(redis.opsForValue()).willReturn(values);
        List<MenuResponse> menus = List.of(
                menuResponse(1L, "후라이드", 23000, false),
                menuResponse(2L, "양념", 25000, true));

        // 1) 저장: 어떤 키·글자·시간으로 넣었는지 잡아 둠
        cache.save(10L, menus);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq("menu-board:10"), json.capture(), eq(Duration.ofMinutes(10)));

        // 2) 읽기: 방금 저장한 글자를 Redis가 돌려준다고 치고 다시 객체로
        given(values.get("menu-board:10")).willReturn(json.getValue());
        List<MenuResponse> found = cache.find(10L);

        assertThat(found).hasSize(2);
        assertThat(found.get(1).getMenuId()).isEqualTo(2L);
        assertThat(found.get(1).getMenuName()).isEqualTo("양념");
        assertThat(found.get(1).getPrice()).isEqualTo(25000);
        assertThat(found.get(1).getImageUrl()).isEqualTo("/images/menu/2.jpg");
        assertThat(found.get(1).isSoldOut()).isTrue();
    }

    @Test
    @DisplayName("캐시에 없으면 null (부르는 쪽이 DB에서 읽음)")
    void findMissing() {
        given(redis.opsForValue()).willReturn(values);
        given(values.get("menu-board:10")).willReturn(null);

        assertThat(cache.find(10L)).isNull();
    }

    @Test
    @DisplayName("Redis가 죽어 있어도 읽기는 null, 저장은 조용히 넘어간다 (손님 응답은 DB로)")
    void redisDown() {
        given(redis.opsForValue()).willThrow(new RedisConnectionFailureException("Redis 꺼짐"));

        assertThat(cache.find(10L)).isNull();
        assertThatCode(() -> cache.save(10L, List.of())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("저장된 글자가 깨져 있으면 null (DB에서 다시 읽게)")
    void brokenJson() {
        given(redis.opsForValue()).willReturn(values);
        given(values.get(anyString())).willReturn("{깨진 JSON");

        assertThat(cache.find(10L)).isNull();
    }

    @Test
    @DisplayName("Redis 쓰기에 실패해도 저장은 예외 없이 넘어간다")
    void saveFailSilently() {
        given(redis.opsForValue()).willReturn(values);
        doThrow(new RedisConnectionFailureException("쓰기 실패"))
                .when(values).set(anyString(), anyString(), any(Duration.class));

        assertThatCode(() -> cache.save(10L, List.of(menuResponse(1L, "후라이드", 23000, false))))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("스위치를 끄면 캐시를 읽지도 저장하지도 않는다 (캐시 넣기 전처럼 매번 DB)")
    void switchOff() {
        cacheSwitch.set(false);

        assertThat(cache.find(10L)).isNull();
        cache.save(10L, List.of(menuResponse(1L, "후라이드", 23000, false)));

        verifyNoInteractions(redis);
    }

    @Test
    @DisplayName("evict 는 그 가게 키만 지운다")
    void evict() {
        cache.evict(10L);

        verify(redis).delete("menu-board:10");
    }
}
