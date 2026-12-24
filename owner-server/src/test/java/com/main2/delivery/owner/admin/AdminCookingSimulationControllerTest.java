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
    @InjectMocks AdminCookingSimulationController controller;

    @Test
    @DisplayName("모드는 대소문자 상관없이, 메뉴 수는 1~5로 맞춤")
    void simulate() {
        controller.simulate(20L, "busy", 9);
        verify(service).simulate(20L, KitchenMode.BUSY, 5);
        controller.simulate(20L, "AUTO", 0);
        verify(service).simulate(20L, KitchenMode.AUTO, 1);
    }

    @Test
    @DisplayName("모르는 모드는 400")
    void invalidMode() {
        assertThatThrownBy(() -> controller.simulate(20L, "FAST", 2)).isInstanceOf(BusinessException.class);
        assertThat(AdminCookingSimulationController.parse("manual")).isEqualTo(KitchenMode.MANUAL);
    }
}
