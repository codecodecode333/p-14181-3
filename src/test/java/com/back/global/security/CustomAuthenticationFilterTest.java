package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.rq.Rq;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class) // 테스트 중 콘솔에 찍힌 로그를 읽을 수 있게 해 준다
public class CustomAuthenticationFilterTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private MemberService memberService;
    @Autowired
    private CustomAuthenticationFilter customAuthenticationFilter;
    @Autowired
    private Rq rq;

    // 필터만 따로 통과시킨다. nextFilter = 필터 다음에 실행될 일(실제로는 시큐리티의 나머지 필터, 컨트롤러)
    // (MockMvc로는 요청이 끝난 뒤 시큐리티 컨텍스트가 비워져서 확인할 수 없다)
    private void passFilter(MockHttpServletRequest request, FilterChain nextFilter) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        // Rq는 "지금 요청"을 RequestContextHolder에서 찾으므로, 필터만 부를 때는 직접 연결해 준다
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));

        try {
            customAuthenticationFilter.doFilter(request, response, nextFilter);
        } finally {
            RequestContextHolder.resetRequestAttributes();
            SecurityContextHolder.clearContext();
        }
    }

    // 필터 다음(결국 시큐리티)이 보게 될 인증 정보
    private Authentication authenticationSeenByNextFilter(MockHttpServletRequest request) throws Exception {
        Authentication[] seen = new Authentication[1];
        passFilter(request, (req, res) -> seen[0] = SecurityContextHolder.getContext().getAuthentication());

        return seen[0];
    }

    @Test
    @DisplayName("요청마다 커스텀 인증 필터를 딱 한 번 지나간다")
    void t1(CapturedOutput output) throws Exception {
        mvc
                .perform(get("/api/v1/posts"))
                .andExpect(status().isOk());

        // 필터는 시큐리티 필터 묶음 안과 서블릿 필터, 두 곳에 등록되지만 OncePerRequestFilter라서 한 번만 실행된다
        // (DEBUG 로그는 test 프로필에서 켜 두었다)
        String log = "Processing request for /api/v1/posts";
        assertThat(output.getOut().split(log, -1).length - 1).isEqualTo(1);
    }

    @Test
    @DisplayName("인증 정보가 틀리면 로그인 없이 볼 수 있는 API여도 컨트롤러 전에 401 (입구컷)")
    void t2() throws Exception {
        mvc
                .perform(
                        get("/api/v1/posts")
                                .header("Authorization", "Bearer wrong-api-key")
                )
                .andDo(print())
                .andExpect(result -> assertThat(result.getHandler()).isNull()) // 컨트롤러까지 가지 않음
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                // 컨트롤러의 실패 응답과 같은 모양
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(jsonPath("$.msg").value("API 키가 유효하지 않습니다."));
    }

    @Test
    @DisplayName("틀린 apiKey 쿠키가 남아 있어도 로그인할 수 있다")
    void t3() throws Exception {
        mvc
                .perform(
                        post("/api/v1/members/login")
                                // 예: DB를 새로 만들어서 브라우저에 남은 apiKey 쿠키가 더 이상 맞지 않는 경우
                                .cookie(new Cookie("apiKey", "wrong-api-key"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andDo(print())
                .andExpect(handler().methodName("login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"));
    }

    @Test
    @DisplayName("틀린 apiKey 쿠키가 남아 있어도 로그아웃할 수 있다")
    void t4() throws Exception {
        mvc
                .perform(
                        delete("/api/v1/members/logout")
                                .cookie(new Cookie("apiKey", "wrong-api-key"))
                )
                .andDo(print())
                .andExpect(handler().methodName("logout"))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("apiKey", 0)); // 틀린 쿠키를 지울 수 있다
    }

    @Test
    @DisplayName("accessToken 재발급은 한 요청에 한 번 (Set-Cookie accessToken 1개)")
    void t5() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        MvcResult result = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 가짜 accessToken + 진짜 apiKey -> apiKey로 확인하고 새 accessToken 발급
                                .header("Authorization", "Bearer %s %s".formatted(actor.getApiKey(), "wrong-access-token"))
                )
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()))
                .andReturn();

        // 인증은 필터 한곳에서만 하고, 컨트롤러의 rq.getActor()는 결과를 꺼내기만 한다
        // (강사 코드처럼 필터와 Rq가 각각 인증하면 -> Set-Cookie accessToken이 2개 실린다)
        long accessTokenCookieCount = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith("accessToken="))
                .count();

        assertThat(accessTokenCookieCount).isEqualTo(1);
    }

    @Test
    @DisplayName("인증에 성공하면 시큐리티 컨텍스트에 SecurityUser(id, username, name)가 들어간다")
    void t6() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/posts");
        request.addHeader("Authorization", "Bearer " + actor.getApiKey());

        Authentication authentication = authenticationSeenByNextFilter(request);

        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isInstanceOf(SecurityUser.class);

        SecurityUser user = (SecurityUser) authentication.getPrincipal();
        assertThat(user.getId()).isEqualTo(actor.getId());
        assertThat(user.getUsername()).isEqualTo("user1");
        assertThat(user.getName()).isEqualTo("유저1");
        assertThat(user.getAuthorities()).isEmpty();
    }

    @Test
    @DisplayName("인증 정보를 보내지 않으면 시큐리티 컨텍스트는 비어 있다")
    void t7() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/posts");

        assertThat(authenticationSeenByNextFilter(request)).isNull();
    }

    @Test
    @DisplayName("관리자로 인증되면 ROLE_ADMIN 권한이 들어간다")
    void t8() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/adm/members");
        request.addHeader("Authorization", "Bearer " + actor.getApiKey());

        Authentication authentication = authenticationSeenByNextFilter(request);

        // 시큐리티는 이 권한을 보고 /api/*/adm/** 요청을 허락한다 (hasRole("ADMIN") = "ROLE_ADMIN" 권한)
        assertThat(authentication.getAuthorities())
                .extracting(Object::toString)
                .containsExactly("ROLE_ADMIN");
    }

    @Test
    @DisplayName("필터가 인증한 회원을 다음 단계(컨트롤러)에서 rq.getActor()로 꺼낸다")
    void t9() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/members/me");
        request.addHeader("Authorization", "Bearer " + actor.getApiKey());

        Member[] seen = new Member[1];
        passFilter(request, (req, res) -> seen[0] = rq.getActor());

        assertThat(seen[0].getId()).isEqualTo(actor.getId());
        assertThat(seen[0].getUsername()).isEqualTo("user1");
    }
}
