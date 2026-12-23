package com.main2.delivery.owner.mldata;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

// 배포용 저장소: S3 버킷 (ML_DATA_STORE=s3, ML_DATA_BUCKET)
// 자격 증명은 기본 체인 → EC2 에 붙인 IAM 역할 (액세스 키를 .env 에 두지 않음)
@Component
@ConditionalOnProperty(name = "ddip.ml-data.store", havingValue = "s3")
public class S3MlDataStore implements MlDataStore {

    private final S3Client s3;
    private final String bucket;

    public S3MlDataStore(@Value("${ddip.ml-data.bucket}") String bucket,
            @Value("${ddip.ml-data.region:ap-northeast-2}") String region) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("ML_DATA_STORE=s3 인데 ML_DATA_BUCKET 이 비어 있음");
        }
        this.bucket = bucket;
        this.s3 = S3Client.builder().region(Region.of(region)).build();
    }

    @Override
    public void write(String key, String text) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType("text/csv; charset=utf-8")
                .build();
        try {
            s3.putObject(request, RequestBody.fromString(text, StandardCharsets.UTF_8));
        } catch (SdkException e) {   // 권한(IAM 역할)·버킷 이름·네트워크
            throw new MlDataException("S3 업로드 실패: " + key, e);
        }
    }

    @Override
    public String read(String key) {
        GetObjectRequest request = GetObjectRequest.builder().bucket(bucket).key(key).build();
        try {
            return s3.getObjectAsBytes(request).asString(StandardCharsets.UTF_8);
        } catch (NoSuchKeyException e) {
            throw new MlDataNotFoundException(key);
        } catch (SdkException e) {
            throw new MlDataException("S3 읽기 실패: " + key, e);
        }
    }
}
