package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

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
    @DisplayName("필터와 컨트롤러가 둘 다 rq.getActor()를 불러도 인증과 accessToken 재발급은 한 번")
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

        // 인증 결과를 요청에 기억해 두므로, 컨트롤러에서 다시 불러도 새로 발급하지 않는다
        // (기억하지 않으면 필터에서 한 번, 컨트롤러에서 한 번 -> Set-Cookie accessToken이 2개 실린다)
        long accessTokenCookieCount = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith("accessToken="))
                .count();

        assertThat(accessTokenCookieCount).isEqualTo(1);
    }
}
