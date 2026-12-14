package com.back.global.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

// 스프링 시큐리티 설정
// 시큐리티는 의존성만 넣으면 "모든 요청은 로그인해야 한다"로 동작한다. (우리 apiKey·accessToken 방식은 모른다)
// -> GET은 401(Basic 로그인 요구), POST/PUT/DELETE는 403(CSRF 토큰 없음)으로 막혀서 테스트 57개가 실패했다.
// 그래서 일단 모든 요청을 허용하고, 인증·인가는 지금까지처럼 우리 코드(Rq)가 한다.
// 시큐리티에게 인증을 하나씩 맡기는 것은 다음 단계들에서 한다.
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {
    private final CustomAuthenticationFilter customAuthenticationFilter;

    // 비밀번호 암호화 도구 (BCrypt)
    // - 같은 비밀번호라도 암호화할 때마다 결과가 다르다. (salt라는 무작위 값을 섞기 때문)
    // - 되돌릴 수 없다. 로그인할 때는 "입력값을 같은 방식으로 섞어 보니 일치하는가"(matches)로 확인한다.
    // - 일부러 느리게(약 0.1초) 만들어서, DB가 털려도 비밀번호를 하나하나 맞혀 보기 어렵다.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) {
        http
                .authorizeHttpRequests(
                        auth -> auth
                                // 지금은 전부 허용 (막는 일은 아직 컨트롤러의 rq.getActor()가 한다)
                                .anyRequest().permitAll()
                )
                .headers(
                        headers -> headers
                                // H2 콘솔 화면은 <frame>으로 되어 있다.
                                // 시큐리티는 기본으로 모든 frame을 막으므로(클릭재킹 방어), 같은 사이트의 frame만 허용한다.
                                .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
                )
                // CSRF 방어를 끈다. (켜 두면 POST/PUT/DELETE마다 CSRF 토큰을 요구한다)
                // CSRF = 다른 사이트가 사용자의 브라우저를 시켜, 쿠키가 자동으로 붙는 요청을 몰래 보내게 하는 공격
                // - Authorization 헤더로 인증하는 요청은 안전하다: 다른 사이트는 우리 헤더를 붙일 수 없다.
                // - 쿠키로 인증하는 요청은 브라우저의 SameSite 기본값(Lax)에 기대고 있다.
                //   (다른 사이트에서 보낸 POST/PUT/DELETE에는 쿠키를 붙이지 않음. 단, 모든 브라우저가 Lax가 기본은 아니다)
                .csrf(AbstractHttpConfigurer::disable)
                // 우리 인증 필터를 시큐리티의 아이디·비밀번호 로그인 필터(UsernamePasswordAuthenticationFilter) 앞에 끼운다.
                // -> 시큐리티가 "인증됐나?"를 따지기 전에 우리 필터가 먼저 요청을 본다.
                .addFilterBefore(customAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
