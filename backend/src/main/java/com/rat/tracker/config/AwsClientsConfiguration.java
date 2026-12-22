package com.rat.tracker.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.textract.TextractClient;

@Configuration
public class AwsClientsConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "s3")
    public S3Client s3Client(@Value("${app.aws.region:us-east-1}") String region) {
        return S3Client.builder()
                .region(Region.of(region))
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.ocr", name = "provider", havingValue = "textract")
    public TextractClient textractClient(@Value("${app.aws.region:us-east-1}") String region) {
        return TextractClient.builder()
                .region(Region.of(region))
                .build();
    }
}
