package com.main2.delivery.owner.mldata;

// 저장소에 그 키의 파일이 없음 (ml-python 이 결과 CSV 를 안 올렸거나 경로가 다름)
public class MlDataNotFoundException extends MlDataException {

    public MlDataNotFoundException(String key) {
        super("ML 데이터 파일 없음: " + key);
    }
}
