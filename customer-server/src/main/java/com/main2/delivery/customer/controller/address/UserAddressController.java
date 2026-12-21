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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.common.security.LoginUser;
import com.main2.delivery.customer.dto.address.AddressSearchResponse;
import com.main2.delivery.customer.dto.address.UserAddressRequest;
import com.main2.delivery.customer.dto.address.UserAddressResponse;
import com.main2.delivery.customer.service.address.UserAddressService;

import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
@RestController
@RequestMapping("/api/customer/addresses")
@RequiredArgsConstructor
public class UserAddressController {

    private final UserAddressService addressService;

    // [1] 내 주소 목록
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
    @UserActivity(type = ActivityType.ADDRESS_UPDATE, targetId = "#addressId")
    @PutMapping("/{addressId}")
    public ApiResponse<UserAddressResponse> update(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable Long addressId,
            @RequestBody UserAddressRequest req) {
        return ApiResponse.ok(addressService.update(loginUser.id(), addressId, req));
    }

    // [4] 주소 삭제
    @UserActivity(type = ActivityType.ADDRESS_DELETE, targetId = "#addressId")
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

    // [6] 주소 검색 (검색어로 주소 후보 목록, 로그인한 고객만)
    // keyword 가 비어 있거나 없으면 서비스에서 400 으로 돌려보냄
    @GetMapping("/search")
    public ApiResponse<List<AddressSearchResponse>> search(
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(addressService.search(keyword));
    }

    // [7] 현재 위치로 주소 찾기 (앱이 보낸 위도·경도 → 주소 한 건)
    @GetMapping("/reverse")
    public ApiResponse<AddressSearchResponse> reverse(
            @RequestParam(required = false) BigDecimal lat,
            @RequestParam(required = false) BigDecimal lng) {
        return ApiResponse.ok(addressService.reverse(lat, lng));
    }
}