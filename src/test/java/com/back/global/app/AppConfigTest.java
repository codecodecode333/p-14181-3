package com.back.global.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
public class AppConfigTest {
    @Test
    @DisplayName("test 프로필로 실행하면 isTest만 true, 운영 모드는 아님")
    void t1() {
        assertThat(AppConfig.isTest()).isTrue();
        assertThat(AppConfig.isDev()).isFalse();
        assertThat(AppConfig.isProd()).isFalse();
        assertThat(AppConfig.isNotProd()).isTrue();
    }
}
