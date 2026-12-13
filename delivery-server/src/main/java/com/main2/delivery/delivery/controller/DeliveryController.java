package com.main2.delivery.delivery.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.core.entity.RobotType;
import com.main2.delivery.delivery.dispatch.DispatchSettings;
import com.main2.delivery.delivery.dto.DeliveryResponse;
import com.main2.delivery.delivery.dto.RobotResponse;
import com.main2.delivery.delivery.service.DeliveryService;

import lombok.RequiredArgsConstructor;

// 관제·디버그용 (/api/delivery/** 는 로그인 필요 → 로컬에서는 DEV_HEADER_ENABLED=true 후 X-Test-* 헤더로 확인)
// assign·start·complete 는 자동 배차(#37) 전에 수동으로 단계를 넘겨 보는 용도. 시연 중 비상 조작에도 씀
@RestController
@RequestMapping("/api/delivery")
@RequiredArgsConstructor 
public class DeliveryController {

    private final DeliveryService deliveryService;
    private final DispatchSettings dispatchSettings;

    @GetMapping("/robots")
    public ApiResponse<List<RobotResponse>> robots(){
        return ApiResponse.ok(deliveryService.getRobots());
    }

    @GetMapping("/deliveries/{orderId}")
    public ApiResponse<DeliveryResponse> delivery(@PathVariable Long orderId) {
        return ApiResponse.ok(deliveryService.getDelivery(orderId));
    }

    @PostMapping("deliveries/{orderId}/assign")
    public ApiResponse<DeliveryResponse> assign(@PathVariable Long orderId, @RequestParam Long robotId){
        return ApiResponse.ok(deliveryService.assign(orderId, robotId)  );
    }

    @PostMapping("deliveries/{orderId}/start")
    public ApiResponse<DeliveryResponse> start(@PathVariable Long orderId){
        return ApiResponse.ok(deliveryService.start(orderId));
    }

    @PostMapping("/deliveries/{orderId}/complete")
    public ApiResponse<DeliveryResponse> complete(@PathVariable Long orderId){
        return ApiResponse.ok(deliveryService.complete(orderId));
    }

    // 배차할 로봇 종류 (#109). ALL = 전체
    @GetMapping("/dispatch/robot-type")
    public ApiResponse<String> dispatchRobotType(){
        return ApiResponse.ok(robotTypeName(dispatchSettings.getRobotType()));
    }

    // 배차할 로봇 종류 바꾸기 (관제 화면 DUDU-53). ?type=SIDEWALK / ROAD, 빼면 전체
    @PutMapping("/dispatch/robot-type")
    public ApiResponse<String> changeDispatchRobotType(@RequestParam(required = false) RobotType type){
        dispatchSettings.setRobotType(type);
        return ApiResponse.ok(robotTypeName(type));
    }

    private String robotTypeName(RobotType type){
        return type == null ? "ALL" : type.name();
    }
}