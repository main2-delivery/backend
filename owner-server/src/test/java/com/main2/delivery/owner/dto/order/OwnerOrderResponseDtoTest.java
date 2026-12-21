package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.UserEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

// 새 주문 알림·주문판에 보이는 주문자 표시명 (닉네임 우선, 없으면 이름 가운데 가림)
class OwnerOrderResponseDtoTest {

    private UserEntity user(String name, String nickname) {
        return UserEntity.builder().loginId("u1").phone("01012345678").passwordHash("x").name(name).nickname(nickname).build();
    }

    @Test
    @DisplayName("닉네임이 있으면 닉네임을 그대로 보여 준다")
    void nickname() {
        assertThat(OwnerOrderResponseDto.customerName(user("김민수", "배고픈곰12"))).isEqualTo("배고픈곰12");
    }

    @Test
    @DisplayName("닉네임이 없으면 이름의 가운데 글자를 가린다 (김민수→김*수, 이준→이*, 남궁민수→남**수)")
    void maskedName() {
        assertThat(OwnerOrderResponseDto.customerName(user("김민수", null))).isEqualTo("김*수");
        assertThat(OwnerOrderResponseDto.customerName(user("이준", " "))).isEqualTo("이*");
        assertThat(OwnerOrderResponseDto.customerName(user("남궁민수", ""))).isEqualTo("남**수");
        assertThat(OwnerOrderResponseDto.customerName(user("김", null))).isEqualTo("김");
    }

    @Test
    @DisplayName("조리 완료 예상 시각 = 접수 시각 + 조리 예상 시간, 둘 중 하나라도 없으면 null (DUDU-86)")
    void estimatedReadyAt() {
        OrderEntity order = OrderEntity.builder().menuAmount(10000).build();
        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order)).isNull();          // 접수 전

        order.setAcceptedAt(LocalDateTime.of(2026, 12, 3, 18, 0));
        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order)).isNull();          // V11 전에 접수한 주문

        order.setCookingMinutes(20);
        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order)).isEqualTo(LocalDateTime.of(2026, 12, 3, 18, 20));
    }

    @Test
    @DisplayName("시연 배속 (DUDU-58): 조리 시간 ÷ 배속 (20분, 20배 → 1분), 1보다 작은 배속은 1로")
    void estimatedReadyAtWithDemoScale() {
        OrderEntity order = OrderEntity.builder().menuAmount(10000).build();
        order.setAcceptedAt(LocalDateTime.of(2026, 12, 3, 18, 0));
        order.setCookingMinutes(20);

        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order, 20)).isEqualTo(LocalDateTime.of(2026, 12, 3, 18, 1));
        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order, 1)).isEqualTo(LocalDateTime.of(2026, 12, 3, 18, 20));
        assertThat(OwnerOrderResponseDto.estimatedReadyAt(order, 0)).isEqualTo(LocalDateTime.of(2026, 12, 3, 18, 20));
    }

    @Test
    @DisplayName("주문자 정보가 없으면 '고객'")
    void noUser() {
        assertThat(OwnerOrderResponseDto.customerName(null)).isEqualTo("고객");
        assertThat(OwnerOrderResponseDto.customerName(user(null, null))).isEqualTo("고객");
    }
}
