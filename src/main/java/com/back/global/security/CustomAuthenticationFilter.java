package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Set;

// 우리 방식(apiKey, accessToken)으로 인증하는 필터. 시큐리티 필터 묶음 안에 끼워 넣는다. (SecurityConfig)
// - OncePerRequestFilter: 한 요청에 딱 한 번만 실행되도록 보장해 주는 필터
//   (@Component라서 스프링 부트가 서블릿 필터로도 한 번 더 등록하지만, 이미 실행됐으면 건너뛴다)
// - 입구컷: 인증 정보를 보냈는데 틀렸다면 컨트롤러에 들어가기 전에 401로 돌려보낸다.
// - 인증 정보를 아예 안 보냈다면 통과시킨다. 로그인 없이 쓰는 API(글 목록 등)도 있기 때문.
//   로그인이 꼭 필요한 API는 시큐리티가 SecurityConfig의 규칙(authenticated)으로 401-1을 응답한다.
// - 인증에 성공하면 그 사실을 시큐리티에게 알린다. (시큐리티 컨텍스트에 인증 정보를 넣는다)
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

        // 3) 인증 정보를 하나도 안 보냈으면 통과 (막을지는 SecurityConfig의 규칙이 정한다)
        boolean isCredentialsEmpty = rq.getHeader("Authorization", "").isBlank()
                && rq.getCookieValue("apiKey", "").isBlank()
                && rq.getCookieValue("accessToken", "").isBlank();

        if (isCredentialsEmpty) return;

        // 4) 무언가 보냈다면 여기서 확인한다. 틀리면 ServiceException(401-1, 401-2, 401-3)
        //    인증 순서(accessToken -> apiKey, 재발급)는 Rq.getActor 한곳에만 둔다. (필터에 똑같이 베끼지 않는다)
        //    결과는 요청에 기억되므로, 컨트롤러에서 rq.getActor()를 다시 불러도 인증을 또 하지 않는다.
        Member actor = rq.getActor();

        // 5) 시큐리티에게 "이 요청은 이 사용자로 인증됐다"고 알린다.
        //    시큐리티는 우리 apiKey·accessToken 방식을 모른다. 대신 시큐리티 컨텍스트에 인증 정보가 들어 있으면
        //    인증된 요청으로 본다. 이 필터가 시큐리티의 로그인 필터들보다 앞에 있는 이유: 그 필터들이 보기 전에 알려 두려고
        authenticateToSecurity(actor);
    }

    private void authenticateToSecurity(Member actor) {
        // 권한(역할): 시큐리티가 인가(이 요청을 해도 되나?)를 판단할 때 쓴다.
        // 역할 이름은 "ROLE_" + 이름 형식 -> SecurityConfig에서 hasRole("ADMIN")으로 검사한다.
        Collection<? extends GrantedAuthority> authorities = actor.isAdmin()
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                : List.of();

        UserDetails user = new SecurityUser(
                actor.getId(),
                actor.getUsername(),
                actor.getName(),
                authorities
        );

        // 인증 정보: (누구인지, 비밀번호, 권한). 이 생성자(3개짜리)로 만들면 "인증 완료" 상태가 된다.
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                user,
                user.getPassword(),
                user.getAuthorities()
        );

        // 이 시점부터 시큐리티는 이 요청을 "인증된 사용자의 요청"으로 본다.
        // (빈 컨텍스트를 새로 만들어 넣는다: 시큐리티 문서가 권하는 방식. 요청이 끝나면 시큐리티가 비운다)
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    // 컨트롤러의 실패 응답(GlobalExceptionHandler)과 같은 모양으로 쓴다: 상태 코드 + { resultCode, msg, data }
    private void writeErrorResponse(HttpServletResponse response, RsData<Void> rsData) throws IOException {
        response.setStatus(rsData.statusCode());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), rsData);
    }
}
