package com.main2.delivery.owner.mldata;

// ml-python 과 CSV 를 주고받는 저장소 (DUDU-130). ml-python 은 DB 에 직접 붙지 않음
//   배포: S3 버킷 (S3MlDataStore, ML_DATA_STORE=s3)
//   개발: 내 PC 폴더 (LocalMlDataStore, 기본값) — ml-python 의 ML_DATA_DIR 과 같은 폴더를 가리켜야 함
// 키는 둘 다 같은 모양: churn/20261223-070000/train.csv
public interface MlDataStore {

    // 실패하면 MlDataException
    void write(String key, String text);

    // 없으면 MlDataNotFoundException, 그 밖의 실패는 MlDataException
    String read(String key);
}
