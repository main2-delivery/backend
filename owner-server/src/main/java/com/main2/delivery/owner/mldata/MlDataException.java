package com.main2.delivery.owner.mldata;

// 저장소 읽기·쓰기 실패 (S3 권한·네트워크, 폴더 쓰기 실패 등)
public class MlDataException extends RuntimeException {

    public MlDataException(String message, Throwable cause) {
        super(message, cause);
    }

    public MlDataException(String message) {
        super(message);
    }
}
