package com.main2.delivery.customer.controller.address;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.address.UserAddressRequest;
import com.main2.delivery.customer.dto.address.UserAddressResponse;
import com.main2.delivery.customer.service.address.UserAddressService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/customer/addresses")
@RequiredArgsConstructor
public class UserAddressController {

    private final UserAddressService addressService;

    // [1] 내 주소 목록
    // @AuthenticationPrincipal : 시큐리티가 로그인 쿠키로 확인해 둔 "현재 사용자"를 꺼내 온다
    // loginUser.id() : 고객 로그인이면 user_id 가 들어 있다 (헤더 X-Test-User-Id 대신)
    @GetMapping
    public ApiResponse<List<UserAddressResponse>> findMyAddresses(
            @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(addressService.findMyAddresses(loginUser.id()));
    }

    // [2] 주소 등록
    @PostMapping
    public ApiResponse<UserAddressResponse> create(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody UserAddressRequest req) {
        return ApiResponse.ok(addressService.create(loginUser.id(), req));
    }

    // [3] 주소 수정
    @PutMapping("/{addressId}")
    public ApiResponse<UserAddressResponse> update(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long addressId,
            @RequestBody UserAddressRequest req) {
        return ApiResponse.ok(addressService.update(loginUser.id(), addressId, req));
    }

    // [4] 주소 삭제
    @DeleteMapping("/{addressId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long addressId) {
        addressService.delete(loginUser.id(), addressId);
        return ApiResponse.ok();
    }

    // [5] 기본 주소 변경
    @PutMapping("/{addressId}/default")
    public ApiResponse<UserAddressResponse> changeDefault(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long addressId) {
        return ApiResponse.ok(addressService.changeDefault(loginUser.id(), addressId));
    }
}