package com.back.global.app;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

// "지금 어떤 모드(프로필)로 실행 중인가?"를 어디서든 물어볼 수 있게 해 주는 도우미
// - dev  : 내 컴퓨터에서 개발할 때 (application.yaml의 profiles.active 기본값)
// - test : 테스트를 돌릴 때 (@ActiveProfiles("test"))
// - prod : 실제 운영 서버
@Configuration
public class AppConfig {
    // static: 스프링 빈이 아닌 곳에서도 AppConfig.isProd()처럼 객체 없이 바로 부를 수 있게 한다.
    private static Environment environment;

    // 스프링이 앱을 시작할 때 이 메서드를 불러 Environment를 넣어 준다 -> static 칸에 보관
    // (생성자가 아니라 setter인 이유: 생성자는 "이 객체"를 준비하는 곳인데, 여기서 하는 일은 static 칸 채우기라서)
    @Autowired
    public void setEnvironment(Environment environment) {
        AppConfig.environment = environment;
    }

    public static boolean isDev() {
        return environment.matchesProfiles("dev");
    }

    // 강사 코드는 !environment.matchesProfiles("test")라서 반대로 동작한다. (test일 때 false)
    public static boolean isTest() {
        return environment.matchesProfiles("test");
    }

    public static boolean isProd() {
        return environment.matchesProfiles("prod");
    }

    public static boolean isNotProd() {
        return !isProd();
    }
}
