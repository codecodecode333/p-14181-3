package com.back.domain.member.member.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.standard.util.Ut;
import jakarta.servlet.http.Cookie;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1MemberControllerTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private MemberService memberService;
    @Value("${custom.jwt.secretKey}")
    private String jwtSecretKey;
    @Autowired
    private PasswordEncoder passwordEncoder;


    @Test
    @DisplayName("회원가입")
    void t1() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "usernew",
                                            "password": "1234",
                                            "name": "무명"
                                        }
                                        """)
                )
                .andDo(print());

        // 응답만 보지 않고, 실제로 DB에 저장됐는지도 확인
        Member member = memberService.findByUsername("usernew").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultCode").value("201-1"))
                .andExpect(jsonPath("$.msg").value("무명님 환영합니다. 회원가입이 완료되었습니다."))
                .andExpect(jsonPath("$.data.id").value(member.getId()))
                .andExpect(jsonPath("$.data.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.name").value("무명"))
                // 응답에 나가면 안 되는 값
                .andExpect(jsonPath("$.data.username").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.apiKey").doesNotExist());
    }

    @Test
    @DisplayName("회원가입하면 비밀번호는 암호화되어 저장된다")
    void t22() throws Exception {
        mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "usernew",
                                            "password": "1234",
                                            "name": "무명"
                                        }
                                        """)
                )
                .andDo(print())
                .andExpect(status().isCreated());

        String savedPassword = memberService.findByUsername("usernew").get().getPassword();

        // DB에는 원래 비밀번호가 아니라 BCrypt로 암호화된 값($2a$...)이 있다
        assertThat(savedPassword).isNotEqualTo("1234");
        assertThat(savedPassword).startsWith("$2a$");
        // 되돌릴 수는 없지만, 입력값이 맞는지는 확인할 수 있다
        assertThat(passwordEncoder.matches("1234", savedPassword)).isTrue();
        assertThat(passwordEncoder.matches("12345", savedPassword)).isFalse();
        // 같은 비밀번호라도 암호화할 때마다 결과가 다르다 (salt)
        assertThat(passwordEncoder.encode("1234")).isNotEqualTo(savedPassword);
    }

    @Test
    @DisplayName("회원가입, with duplicated username")
    void t2() throws Exception {
        long countBefore = memberService.count();

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234",
                                            "name": "가짜유저1"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.resultCode").value("409-1"))
                .andExpect(jsonPath("$.msg").value("이미 존재하는 아이디입니다."));

        // 실패했으니 회원 수도 그대로여야 한다
        assertThat(memberService.count()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("회원가입, with too short password")
    void t3() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "usernew",
                                            "password": "12",
                                            "name": "무명"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.resultCode").value("400-1"))
                .andExpect(jsonPath("$.msg").value("password-Size-size must be between 4 and 30"));
    }

    @Test
    @DisplayName("로그인")
    void t4() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%s님 환영합니다.".formatted(member.getName())))
                .andExpect(jsonPath("$.data.item.id").value(member.getId()))
                .andExpect(jsonPath("$.data.item.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.name").value(member.getName()))
                // 로그인의 목적: 본인의 apiKey를 받는 것
                .andExpect(jsonPath("$.data.apiKey").value(member.getApiKey()))
                // 브라우저용: 같은 apiKey가 쿠키로도 내려온다 (모든 주소에, JS는 못 읽게)
                .andExpect(cookie().value("apiKey", member.getApiKey()))
                .andExpect(cookie().path("apiKey", "/"))
                .andExpect(cookie().httpOnly("apiKey", true))
                // accessToken(JWT)도 본문과 쿠키로 발급된다
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(cookie().exists("accessToken"))
                .andExpect(cookie().path("accessToken", "/"))
                .andExpect(cookie().httpOnly("accessToken", true));
    }

    @Test
    @DisplayName("로그인, with wrong password")
    void t5() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "wrong-password"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("아이디 또는 비밀번호가 일치하지 않습니다."))
                .andExpect(jsonPath("$.data").doesNotExist())
                // 로그인에 실패했으면 쿠키도 내려오면 안 된다
                .andExpect(cookie().doesNotExist("apiKey"))
                .andExpect(cookie().doesNotExist("accessToken"));
    }

    @Test
    @DisplayName("로그인, with nonexistent username")
    void t6() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "nobody",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andDo(print());

        // t5(비밀번호 틀림)와 완전히 같은 응답이어야 한다: 아이디 존재 여부가 새어 나가지 않음
        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("아이디 또는 비밀번호가 일치하지 않습니다."))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("내 정보")
    void t7() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                // 내 정보는 RsData(resultCode, msg, data)로 감싸지 않고 회원 정보만 준다
                .andExpect(jsonPath("$.resultCode").doesNotExist())
                .andExpect(jsonPath("$.id").value(actor.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(actor.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(actor.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.name").value(actor.getName()))
                .andExpect(jsonPath("$.username").value(actor.getUsername()))
                // 내 정보여도 apiKey, 비밀번호는 내보내지 않는다
                .andExpect(jsonPath("$.apiKey").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("내 정보, without authorization")
    void t8() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                )
                .andDo(print());

        resultActions
                // 로그인이 필요한 API: 시큐리티(authenticated())가 컨트롤러 전에 막는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."));
    }

    @Test
    @DisplayName("내 정보, with apiKey cookie")
    void t9() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 브라우저처럼 헤더 없이 쿠키만 보냄
                                .cookie(new Cookie("apiKey", actor.getApiKey()))
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()));
    }

    @Test
    @DisplayName("내 정보, header has priority over cookie")
    void t10() throws Exception {
        Member headerOwner = memberService.findByUsername("user1").get();
        Member cookieOwner = memberService.findByUsername("user2").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + headerOwner.getApiKey())
                                .cookie(new Cookie("apiKey", cookieOwner.getApiKey()))
                )
                .andDo(print());

        // 둘 다 오면 헤더(일부러 넣은 쪽)의 주인으로 인증된다
        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(headerOwner.getId()));
    }

    @Test
    @DisplayName("내 정보, with wrong apiKey cookie")
    void t11() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .cookie(new Cookie("apiKey", "wrong-api-key"))
                )
                .andDo(print());

        resultActions
                // 입구컷: 인증 정보가 틀려서 필터에서 거절됐다 -> 컨트롤러까지 가지 않는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(jsonPath("$.msg").value("API 키가 유효하지 않습니다."));
    }

    @Test
    @DisplayName("로그아웃")
    void t13() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/members/logout")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("로그아웃 되었습니다."))
                // 브라우저가 apiKey 쿠키를 지우도록: 빈 값, 수명 0, 만들 때와 같은 Path
                .andExpect(cookie().value("apiKey", ""))
                .andExpect(cookie().maxAge("apiKey", 0))
                .andExpect(cookie().path("apiKey", "/"))
                .andExpect(cookie().httpOnly("apiKey", true))
                // accessToken 쿠키도 같은 방식으로 지운다
                .andExpect(cookie().value("accessToken", ""))
                .andExpect(cookie().maxAge("accessToken", 0))
                .andExpect(cookie().path("accessToken", "/"))
                .andExpect(cookie().httpOnly("accessToken", true));
    }

    @Test
    @DisplayName("내 정보, accessToken has priority over apiKey")
    void t14() throws Exception {
        Member tokenOwner = memberService.findByUsername("user1").get();
        Member apiKeyOwner = memberService.findByUsername("user2").get();
        String accessToken = memberService.genAccessToken(tokenOwner);

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // "Bearer {apiKey} {accessToken}": apiKey는 user2, accessToken은 user1
                                .header("Authorization", "Bearer %s %s".formatted(apiKeyOwner.getApiKey(), accessToken))
                )
                .andDo(print());

        // 진짜 accessToken이 있으면 그것으로 인증된다 -> user1
        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tokenOwner.getId()))
                // accessToken으로 인증해도 내 정보는 빠짐없이 나와야 한다
                .andExpect(jsonPath("$.name").value(tokenOwner.getName()))
                .andExpect(jsonPath("$.createDate").isNotEmpty());
    }

    @Test
    @DisplayName("내 정보, with invalid accessToken falls back to apiKey")
    void t15() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer %s %s".formatted(actor.getApiKey(), "wrong-access-token"))
                )
                .andDo(print());

        // accessToken이 가짜(또는 만료)면 실패시키지 않고 apiKey로 확인한다
        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()));
    }

    @Test
    @DisplayName("내 정보, with accessToken cookie only (apiKey is required)")
    void t16() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String accessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .cookie(new Cookie("accessToken", accessToken))
                )
                .andDo(print());

        // apiKey는 필수: 진짜 accessToken만 있어도 apiKey가 없으면 거절
        resultActions
                // 입구컷: 인증 정보가 틀려서 필터에서 거절됐다 -> 컨트롤러까지 가지 않는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"));
    }

    @Test
    @DisplayName("내 정보, with apiKey and accessToken cookies")
    void t17() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String accessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 로그인 후 브라우저가 자동으로 보내는 모양
                                .cookie(
                                        new Cookie("apiKey", actor.getApiKey()),
                                        new Cookie("accessToken", accessToken)
                                )
                )
                .andDo(print());

        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()));
    }

    @Test
    @DisplayName("내 정보, with old-style accessToken (no name claim) falls back to apiKey")
    void t18() throws Exception {
        Member tokenOwner = memberService.findByUsername("user1").get();
        Member apiKeyOwner = memberService.findByUsername("user2").get();
        // name을 넣기 전 방식으로 발급된 토큰 (서명은 진짜)
        String oldStyleToken = Ut.jwt.toString(
                jwtSecretKey,
                60,
                Map.of("id", tokenOwner.getId(), "username", tokenOwner.getUsername())
        );

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer %s %s".formatted(apiKeyOwner.getApiKey(), oldStyleToken))
                )
                .andDo(print());

        // 500 에러가 아니라, 토큰을 못 쓰는 것으로 보고 apiKey(user2)로 인증한다
        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(apiKeyOwner.getId()));
    }

    @Test
    @DisplayName("accessToken이 유효하지 않으면 apiKey로 확인하고 새 accessToken을 발급")
    void t19() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer %s %s".formatted(actor.getApiKey(), "wrong-access-token"))
                )
                .andDo(print());

        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()))
                // 새 accessToken이 쿠키(브라우저용)와 Authorization 응답 헤더(앱용) 양쪽으로 온다
                .andExpect(cookie().path("accessToken", "/"))
                .andExpect(cookie().httpOnly("accessToken", true))
                .andExpect(result -> {
                    String cookieAccessToken = result.getResponse().getCookie("accessToken").getValue();
                    String headerAccessToken = result.getResponse().getHeader("Authorization");

                    assertThat(cookieAccessToken).isNotBlank();
                    assertThat(headerAccessToken).isEqualTo(cookieAccessToken);

                    // 새 토큰은 진짜이고, 주인은 apiKey의 주인(user1)이다
                    assertThat(memberService.payload(headerAccessToken))
                            .containsEntry("id", actor.getId())
                            .containsEntry("name", actor.getName());
                });
    }

    @Test
    @DisplayName("정말로 만료된 accessToken 쿠키도 apiKey 쿠키로 확인하고 새로 발급")
    void t20() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        // 수명 -1초: 만들자마자 만료된 진짜 토큰 (서명은 맞다)
        String expiredAccessToken = Ut.jwt.toString(
                jwtSecretKey,
                -1,
                Map.of("id", actor.getId(), "username", actor.getUsername(), "name", actor.getName())
        );

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 브라우저: 20분이 지나 만료된 accessToken 쿠키 + apiKey 쿠키
                                .cookie(
                                        new Cookie("apiKey", actor.getApiKey()),
                                        new Cookie("accessToken", expiredAccessToken)
                                )
                )
                .andDo(print());

        resultActions
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(actor.getId()))
                .andExpect(result -> {
                    String newAccessToken = result.getResponse().getCookie("accessToken").getValue();

                    assertThat(newAccessToken).isNotEqualTo(expiredAccessToken);
                    assertThat(memberService.payload(newAccessToken)).containsEntry("id", actor.getId());
                });
    }

    @Test
    @DisplayName("accessToken이 유효하거나 아예 없으면 새로 발급하지 않는다")
    void t21() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String validAccessToken = memberService.genAccessToken(actor);

        // 1) 진짜 accessToken -> 그대로 쓰면 되므로 새로 발급할 이유가 없다
        mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer %s %s".formatted(actor.getApiKey(), validAccessToken))
                )
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("accessToken"))
                .andExpect(header().doesNotExist("Authorization"));

        // 2) apiKey만 보냄 -> accessToken을 쓰지 않는 클라이언트로 보고 발급하지 않는다
        mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("accessToken"))
                .andExpect(header().doesNotExist("Authorization"));
    }

    @Test
    @DisplayName("내 정보, with sample member apiKey (= username)")
    void t12() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 샘플 회원은 apiKey가 username과 같아서 DB를 안 봐도 바로 요청할 수 있다
                                .header("Authorization", "Bearer user1")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("user1"))
                .andExpect(jsonPath("$.name").value("유저1"));
    }
}
