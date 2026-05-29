package com.fakenews.system;

import com.fakenews.system.config.ModelServiceProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(ModelServiceProperties.class)
@MapperScan("com.fakenews.system.mapper")
public class FakeNewsDetectionApplication {

    public static void main(String[] args) {
        SpringApplication.run(FakeNewsDetectionApplication.class, args);
    }
}
