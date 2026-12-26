package com.main2.delivery.owner.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.KitchenMode;
import com.main2.delivery.owner.service.kitchen.CookingSimulationService;

@ExtendWith(MockitoExtension.class)
class AdminCookingSimulationControllerTest {

    @Mock CookingSimulationService service;
    @Mock com.main2.delivery.owner.service.kitchen.StoreCookingLearningService storeLearning;
    @InjectMocks AdminCookingSimulationController controller;

    @Test
    @DisplayName("모드는 대소문자 상관없이, 메뉴 수는 1~5로 맞춤")
    void simulate() {
        controller.simulate(20L, "busy", 9, null);
        verify(service).simulate(20L, KitchenMode.BUSY, 5);
        controller.simulate(20L, "AUTO", 0, null);
        verify(service).simulate(20L, KitchenMode.AUTO, 1);
    }

    @Test
    @DisplayName("source 를 주면 그 모델로 (DUDU-116 매장별 학습), 모르는 source 는 400")
    void source() {
        controller.simulate(20L, "busy", 2, "DEMO");
        verify(service).simulate(20L, KitchenMode.BUSY, 2, "demo");
        assertThatThrownBy(() -> controller.simulate(20L, "busy", 2, "test")).isInstanceOf(BusinessException.class);
    }

    @Test
    void learningStatusOnlyReadsSelectedStore() {
        controller.learning(20L, "DEMO");
        verify(storeLearning).state(20L, com.main2.delivery.core.entity.CookingDataSource.DEMO);
        assertThatThrownBy(() -> controller.learning(20L, "bad")).isInstanceOf(BusinessException.class);
        org.mockito.Mockito.verifyNoMoreInteractions(storeLearning, service);
    }

    @Test
    @DisplayName("모르는 모드는 400")
    void invalidMode() {
        assertThatThrownBy(() -> controller.simulate(20L, "FAST", 2, null)).isInstanceOf(BusinessException.class);
        assertThat(AdminCookingSimulationController.parse("manual")).isEqualTo(KitchenMode.MANUAL);
    }
}
