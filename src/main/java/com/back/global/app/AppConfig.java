package com.back.global.app;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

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

    // 비밀번호 암호화 도구 (BCrypt)
    // - 같은 비밀번호라도 암호화할 때마다 결과가 다르다. (salt라는 무작위 값을 섞기 때문)
    // - 되돌릴 수 없다. 로그인할 때는 "입력값을 같은 방식으로 섞어 보니 일치하는가"(matches)로 확인한다.
    // - 일부러 느리게(약 0.1초) 만들어서, DB가 털려도 비밀번호를 하나하나 맞혀 보기 어렵다.
    //
    // SecurityConfig에 두었다가 여기로 옮겼다. (순환 참조)
    //   memberService -> passwordEncoder(SecurityConfig의 @Bean 메서드라 SecurityConfig 객체가 먼저 필요)
    //   -> securityConfig -> customAuthenticationFilter -> rq -> memberService ... (처음으로 되돌아옴)
    //   서로가 서로를 먼저 만들어 달라고 해서, 스프링이 아무것도 만들 수 없다.
    //   -> 아무것도 필요 없는 AppConfig로 옮기면 고리가 끊긴다.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
