package com.main2.delivery.owner.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.owner.dto.kitchen.CookingDemoRetrainRequestDto;
import com.main2.delivery.owner.dto.kitchen.CookingModelDto;
import com.main2.delivery.owner.dto.kitchen.CookingModelStatusResponseDto;
import com.main2.delivery.owner.dto.kitchen.CookingRetrainRequestDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.service.kitchen.CookingDemoRetrainService;
import com.main2.delivery.owner.service.kitchen.CookingRetrainService;

// 관리자 조리 시간 모델 화면 응답 (DUDU-116, V30)
@ExtendWith(MockitoExtension.class)
class AdminCookingModelControllerTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 3, 0);

    @Mock CookingRetrainService service;
    @Mock CookingDemoRetrainService demoService;
    @InjectMocks AdminCookingModelController controller;

    private static CookingModelEntity model() {
        return CookingModelEntity.of("demo-2", CookingDataSource.DEMO, "original", true, 28, 12, T,
                new CookingModelEntity.Scores(8.0, 1.0, 0.5), new CookingModelEntity.Scores(1.4, 0.6, 0.7), 0.3, T);
    }

    @Test
    @DisplayName("상태: 재학습 전 source 는 original, 쌓인 완료 수와 최근 기록")
    void status() {
        given(service.active(CookingDataSource.REAL)).willReturn(Optional.empty());
        given(service.active(CookingDataSource.DEMO)).willReturn(Optional.of(model()));
        given(service.pendingCount(CookingDataSource.REAL)).willReturn(3L);
        given(service.pendingCount(CookingDataSource.DEMO)).willReturn(7L);
        given(service.recent(10)).willReturn(List.of(model()));
        given(service.autoMinimum()).willReturn(30);

        CookingModelStatusResponseDto body = controller.status().data();

        assertThat(body.autoMinimum()).isEqualTo(30);
        assertThat(body.manualMinimum()).isEqualTo(15);
        assertThat(body.sources()).containsExactly(
                new CookingModelStatusResponseDto.SourceStatus("REAL", "original", 3),
                new CookingModelStatusResponseDto.SourceStatus("DEMO", "demo-2", 7));
        assertThat(body.recent()).extracting(CookingModelDto::status).containsExactly("ACTIVE");
    }

    @Test
    @DisplayName("지금 재학습: 소문자도 받음, 잘못된 source 는 400")
    void retrain() {
        given(service.retrainNow(CookingDataSource.DEMO)).willReturn(model());

        assertThat(controller.retrain(new CookingRetrainRequestDto("demo")).data().newMae()).isEqualTo(1.4);
        for (String bad : new String[] {null, "test"}) {
            assertThatThrownBy(() -> controller.retrain(new CookingRetrainRequestDto(bad)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_INVALID_SOURCE);
        }
    }

    @Test
    @DisplayName("시연 데이터로 재학습: 가게 차이 그대로 넘김, 빠지면 400")
    void retrainDemo() {
        given(demoService.retrain(6)).willReturn(model());

        assertThat(controller.retrainDemo(new CookingDemoRetrainRequestDto(6.0)).data().status()).isEqualTo("ACTIVE");
        assertThatThrownBy(() -> controller.retrainDemo(new CookingDemoRetrainRequestDto(null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(OwnerErrorCode.COOKING_DEMO_INVALID_SHIFT);
    }
}
