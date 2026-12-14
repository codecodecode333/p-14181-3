package com.back.global.security;

import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Set;

// 우리 방식(apiKey, accessToken)으로 인증하는 필터. 시큐리티 필터 묶음 안에 끼워 넣는다. (SecurityConfig)
// - OncePerRequestFilter: 한 요청에 딱 한 번만 실행되도록 보장해 주는 필터
//   (@Component라서 스프링 부트가 서블릿 필터로도 한 번 더 등록하지만, 이미 실행됐으면 건너뛴다)
// - 입구컷: 인증 정보를 보냈는데 틀렸다면 컨트롤러에 들어가기 전에 401로 돌려보낸다.
// - 인증 정보를 아예 안 보냈다면 통과시킨다. 로그인 없이 쓰는 API(글 목록 등)도 있기 때문.
//   로그인이 꼭 필요한 API는 지금처럼 컨트롤러의 rq.getActor()가 401-1로 막는다.
@Component
@RequiredArgsConstructor
public class CustomAuthenticationFilter extends OncePerRequestFilter {
    // 인증 없이 쓰는 API ("메서드 주소")
    // 쿠키에 오래된(틀린) apiKey가 남아 있어도 가입, 로그인, 로그아웃은 할 수 있어야 한다.
    // (여기서 막으면 틀린 쿠키를 지우러 로그아웃하는 것조차 401이 된다)
    private static final Set<String> PUBLIC_APIS = Set.of(
            "POST /api/v1/members",         // 회원가입
            "POST /api/v1/members/login",   // 로그인
            "DELETE /api/v1/members/logout" // 로그아웃
    );

    private final Rq rq;
    private final ObjectMapper objectMapper; // 스프링 MVC가 응답을 JSON으로 바꿀 때 쓰는 것과 같은 도구

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        logger.debug("Processing request for " + request.getRequestURI());

        try {
            authenticate(request);
        } catch (ServiceException e) {
            // 필터는 컨트롤러 바깥이라 GlobalExceptionHandler(@ControllerAdvice)가 예외를 잡아 주지 않는다.
            // (잡지 않으면 예외가 그대로 튀어 나가서 서버 오류가 된다) -> 응답을 직접 쓰고 여기서 끝낸다.
            writeErrorResponse(response, e.getRsData());
            return;
        }

        // 인증 통과(또는 인증할 필요 없음) -> 다음 필터로, 결국 컨트롤러로
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request) {
        // 1) API 요청이 아니면 상관없다. (H2 콘솔, Swagger 화면 등)
        if (!request.getRequestURI().startsWith("/api/")) return;

        // 2) 인증 없이 쓰는 API
        if (PUBLIC_APIS.contains(request.getMethod() + " " + request.getRequestURI())) return;

        // 3) 인증 정보를 하나도 안 보냈으면 통과 (막을지는 컨트롤러가 정한다)
        boolean isCredentialsEmpty = rq.getHeader("Authorization", "").isBlank()
                && rq.getCookieValue("apiKey", "").isBlank()
                && rq.getCookieValue("accessToken", "").isBlank();

        if (isCredentialsEmpty) return;

        // 4) 무언가 보냈다면 여기서 확인한다. 틀리면 ServiceException(401-1, 401-2, 401-3)
        //    인증 순서(accessToken -> apiKey, 재발급)는 Rq.getActor 한곳에만 둔다. (필터에 똑같이 베끼지 않는다)
        //    결과는 요청에 기억되므로, 컨트롤러에서 rq.getActor()를 다시 불러도 인증을 또 하지 않는다.
        rq.getActor();
    }

    // 컨트롤러의 실패 응답(GlobalExceptionHandler)과 같은 모양으로 쓴다: 상태 코드 + { resultCode, msg, data }
    private void writeErrorResponse(HttpServletResponse response, RsData<Void> rsData) throws IOException {
        response.setStatus(rsData.statusCode());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), rsData);
    }
}
