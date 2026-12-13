package com.main2.delivery.owner.controller.image;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.image.ImageUploadResponseDto;
import com.main2.delivery.owner.service.image.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

// 이미지 업로드 공통 API (가게 대표 이미지, 메뉴 사진)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/images")
public class ImageController {

    private final ImageService imageService;

    // multipart/form-data, 필드 이름 file. 업주만 들어오는 것은 시큐리티 주소 규칙(/api/owner/**)이 확인한다
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ImageUploadResponseDto> upload(@RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(imageService.upload(file));
    }
}
