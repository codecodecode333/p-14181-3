package com.back.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// 우리 방식(apiKey, accessToken)으로 인증하는 필터. 시큐리티 필터 묶음 안에 끼워 넣는다. (SecurityConfig)
// - OncePerRequestFilter: 한 요청에 딱 한 번만 실행되도록 보장해 주는 필터
//   (@Component라서 스프링 부트가 서블릿 필터로도 한 번 더 등록하지만, 이미 실행됐으면 건너뛴다)
// - 지금은 요청이 지나가는 것만 기록한다. 인증은 다음 단계에서 붙인다.
@Component
@RequiredArgsConstructor
public class CustomAuthenticationFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        // System.out.println 대신 로거: 로그 레벨로 켜고 끌 수 있다. (dev, test에서만 DEBUG를 켬)
        logger.debug("Processing request for " + request.getRequestURI());

        // 다음 필터로 넘긴다. 이 줄이 없으면 요청이 여기서 멈춰서 컨트롤러까지 가지 않는다. (빈 응답)
        filterChain.doFilter(request, response);
    }
}
