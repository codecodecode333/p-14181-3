package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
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
import java.util.Map;
import java.util.Set;

// 우리 방식(apiKey, accessToken)으로 인증하는 필터. 시큐리티 필터 묶음 안에 끼워 넣는다. (SecurityConfig)
// 인증은 여기 한곳에서만 한다. 컨트롤러는 rq.getActor()로 결과(회원)를 꺼내 쓰기만 한다.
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

    private final MemberService memberService;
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

        // 4) 무언가 보냈다면 여기서 확인한다. 틀리면 ServiceException(401-1, 401-2, 401-3) -> 컨트롤러까지 안 간다
        Member actor = findActor();

        // 5) 컨트롤러가 rq.getActor()로 꺼낼 수 있게 맡겨 둔다.
        rq.setActor(actor);

        // 6) 시큐리티에게 "이 요청은 이 사용자로 인증됐다"고 알린다.
        //    시큐리티는 우리 apiKey·accessToken 방식을 모른다. 대신 시큐리티 컨텍스트에 인증 정보가 들어 있으면
        //    인증된 요청으로 본다. 이 필터가 시큐리티의 로그인 필터들보다 앞에 있는 이유: 그 필터들이 보기 전에 알려 두려고
        authenticateToSecurity(actor);
    }

    // 요청을 보낸 회원 찾기 (원래 Rq.getActor에 있던 인증 순서를 그대로 옮겨 왔다)
    // 인증 정보를 찾는 곳: Authorization 헤더(Postman, 앱) -> 쿠키(브라우저)
    //   헤더 모양: "Bearer {apiKey}" 또는 "Bearer {apiKey} {accessToken}"
    // 회원을 확인하는 순서: accessToken(서명만 확인) -> 없거나 가짜·만료면 apiKey(DB 조회)
    //   apiKey는 필수, accessToken은 선택
    //   보낸 accessToken이 가짜·만료였다면 새 accessToken을 발급해 응답(쿠키, Authorization 헤더)에 싣는다.
    // 인증 실패는 모두 401(= 누구인지 증명이 없거나 틀림). 끝번호로 이유를 구분한다.
    //   401-1 apiKey 없음 / 401-2 Bearer 형식 아님 / 401-3 틀린 apiKey
    private Member findActor() {
        String apiKey;
        String accessToken;

        // 1) Authorization 헤더 먼저: 보내는 쪽이 "일부러" 넣은 것이므로 우선한다.
        String authorization = rq.getHeader("Authorization", ""); // 없으면 "" (null이 오지 않는다)

        if (!authorization.isBlank()) {
            // 헤더가 있는데 모양이 틀리면 쿠키로 넘어가지 않고 바로 실패시킨다.
            // (조용히 쿠키로 넘어가면 잘못 보낸 걸 알아챌 수 없다)
            if (!authorization.startsWith("Bearer "))
                throw new ServiceException("401-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

            // 띄어쓰기로 최대 3조각: [0] Bearer, [1] apiKey, [2] accessToken(없을 수도 있음)
            String[] authorizationBits = authorization.split(" ", 3);
            apiKey = authorizationBits[1];
            accessToken = authorizationBits.length == 3 ? authorizationBits[2] : "";
        } else {
            // 2) 헤더가 없으면 쿠키: 브라우저가 "자동으로" 붙인 것
            apiKey = rq.getCookieValue("apiKey", "");
            accessToken = rq.getCookieValue("accessToken", "");
        }

        // 3) apiKey는 필수: accessToken만 보낸 요청은 거절한다.
        if (apiKey.isBlank())
            throw new ServiceException("401-1", "로그인 후 이용해주세요.");

        // 4) accessToken이 있고 진짜(서명 일치, 만료 전)면 그 안의 정보로 회원 객체를 만든다. (DB 조회 없음)
        Member member = null;
        boolean isAccessTokenExists = !accessToken.isBlank();
        boolean isAccessTokenValid = false;

        if (isAccessTokenExists) {
            Map<String, Object> payload = memberService.payload(accessToken);

            if (payload != null) {
                int id = (int) payload.get("id");
                String username = (String) payload.get("username");
                String name = (String) payload.get("name");

                // 서명이 맞으니 내용을 믿어도 된다. 대신 이 객체에는 토큰에 담긴 id, username, name만 있다.
                member = new Member(id, username, name);
                isAccessTokenValid = true;
            }
        }

        // 5) accessToken이 없거나 가짜·만료면 apiKey로 확인 (DB 조회)
        if (member == null)
            member = memberService.findByApiKey(apiKey)
                    .orElseThrow(() -> new ServiceException("401-3", "API 키가 유효하지 않습니다."));

        // 6) accessToken을 보냈는데 쓸 수 없었다면(만료·가짜), apiKey로 확인한 회원에게 새 accessToken을 발급한다.
        //    = apiKey가 리프레시 토큰 역할. 다음 요청부터는 새 accessToken으로 다시 DB 없이 인증된다.
        if (isAccessTokenExists && !isAccessTokenValid) {
            String newAccessToken = memberService.genAccessToken(member);

            rq.setCookie("accessToken", newAccessToken);   // 브라우저: 쿠키가 자동으로 바뀐다
            rq.setHeader("Authorization", newAccessToken); // 앱, Postman: 응답 헤더에서 꺼내 다음 요청에 쓴다
        }

        return member;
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
