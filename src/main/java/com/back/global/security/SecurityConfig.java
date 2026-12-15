package com.back.global.security;

import com.back.global.rsData.RsData;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

// 스프링 시큐리티 설정
// 시큐리티는 의존성만 넣으면 "모든 요청은 로그인해야 한다"로 동작한다. (우리 apiKey·accessToken 방식은 모른다)
// -> GET은 401(Basic 로그인 요구), POST/PUT/DELETE는 403(CSRF 토큰 없음)으로 막혀서 테스트 57개가 실패했다.
// 역할 나누기
// - 인증(누구인가?): 우리 필터(CustomAuthenticationFilter)가 apiKey·accessToken으로 확인하고 시큐리티에게 알려 준다.
// - 인가(이 요청을 해도 되나?): 시큐리티가 아래 규칙으로 판단한다.
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {
    private final CustomAuthenticationFilter customAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) {
        http
                .authorizeHttpRequests(
                        auth -> auth
                                // 관리자 API는 관리자 역할(ROLE_ADMIN)이 있어야 한다.
                                // -> 관리자 컨트롤러마다 있던 "관리자인가?" 검사를 여기 한 줄로 대신한다.
                                .requestMatchers("/api/*/adm/**").hasRole("ADMIN")
                                // 나머지는 아직 전부 허용 (로그인이 필요한 API는 아직 컨트롤러의 rq.getActor()가 막는다)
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
                .addFilterBefore(customAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // 시큐리티가 막았을 때의 응답. 기본 응답 대신 우리 실패 응답 모양({ resultCode, msg, data })으로 쓴다.
                .exceptionHandling(
                        exceptionHandling -> exceptionHandling
                                // 인증 안 된 사람(익명)이 막힌 곳에 옴 -> 401 (누구인지 모름)
                                .authenticationEntryPoint(
                                        (request, response, authException) ->
                                                writeErrorResponse(response, new RsData<>("401-1", "로그인 후 이용해주세요."))
                                )
                                // 인증은 됐지만 권한이 없음 (예: 일반 회원이 관리자 API) -> 403
                                .accessDeniedHandler(
                                        (request, response, accessDeniedException) ->
                                                writeErrorResponse(response, new RsData<>("403-1", "권한이 없습니다."))
                                )
                );

        return http.build();
    }

    // 컨트롤러의 실패 응답(GlobalExceptionHandler)과 같은 모양으로 쓴다. (CustomAuthenticationFilter와 같은 방식)
    private void writeErrorResponse(HttpServletResponse response, RsData<Void> rsData) throws IOException {
        response.setStatus(rsData.statusCode());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), rsData);
    }
}
