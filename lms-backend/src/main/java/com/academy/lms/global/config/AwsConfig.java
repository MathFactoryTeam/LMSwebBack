package com.academy.lms.global.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sesv2.SesV2Client;

/**
 * AWS 클라이언트. 자격 증명은 기본 체인(환경 변수 AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY)에서 읽는다.
 * IAM 사용자에게는 이 버킷의 객체 읽기, 쓰기, 삭제와 SES 발송 권한만 준다.
 */
@Configuration
public class AwsConfig {

    @Bean
    @ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3", matchIfMissing = true)
    public S3Client s3Client(AppProperties.Storage storage) {
        return S3Client.builder().region(Region.of(storage.region())).build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3", matchIfMissing = true)
    public S3Presigner s3Presigner(AppProperties.Storage storage) {
        return S3Presigner.builder().region(Region.of(storage.region())).build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.mail.provider", havingValue = "ses")
    public SesV2Client sesV2Client(AppProperties.Mail mail) {
        return SesV2Client.builder().region(Region.of(mail.region())).build();
    }
}
