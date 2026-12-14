package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.standard.util.Ut;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AuthTokenServiceTest {
    @Autowired
    private MemberService memberService;
    @Autowired
    private AuthTokenService authTokenService;

    // 서비스와 같은 설정 값을 쓴다 (application.yaml의 custom.*)
    // 서명용 시크릿 키: 서버만 알아야 하는 비밀 값 (HMAC은 최소 32바이트 = 256비트 이상이어야 한다)
    @Value("${custom.jwt.secretKey}")
    private String secret;
    // 토큰 수명(초)
    @Value("${custom.accessToken.expirationSeconds}")
    private int expireSeconds;

    @Test
    @DisplayName("authTokenService 서비스가 존재한다.")
    void t1() {
        assertThat(authTokenService).isNotNull();
    }

    @Test
    @DisplayName("jjwt로 JWT 생성, {name=\"Paul\", age=23}")
    void t2() {
        SecretKey secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));

        // 발행 시각과 만료 시각
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + 1000L * expireSeconds);

        // 토큰 안에 담을 내용(payload)
        Map<String, Object> payload = Map.of(
                "name", "Paul",
                "age", 23
        );

        String jwt = Jwts.builder()
                .claims(payload)        // 내용
                .issuedAt(issuedAt)     // 발행 시각
                .expiration(expiration) // 만료 시각
                .signWith(secretKey)    // 시크릿 키로 서명
                .compact();             // 문자열로 만들기

        System.out.println("jwt = " + jwt);

        assertThat(jwt).isNotBlank();
        // JWT 모양: 헤더.내용.서명 (점으로 구분된 3조각)
        assertThat(jwt.split("\\.")).hasSize(3);
    }

    @Test
    @DisplayName("Ut.jwt.toString 으로 JWT 생성, {name=\"Paul\", age=23}")
    void t3() {
        Map<String, Object> payload = Map.of("name", "Paul", "age", 23);

        String jwt = Ut.jwt.toString(
                secret,
                expireSeconds,
                payload
        );

        assertThat(jwt).isNotBlank();
        // 내용 조각은 시크릿 키 없이도 읽을 수 있다 (암호화가 아니라 Base64 글자 바꾸기일 뿐)
        assertThat(decodePayloadPart(jwt))
                .contains("\"name\":\"Paul\"")
                .contains("\"age\":23");
    }

    @Test
    @DisplayName("authTokenService.genAccessToken(member): 내용에 회원 id, username, name이 들어 있다")
    void t4() {
        Member memberUser1 = memberService.findByUsername("user1").get();

        String accessToken = authTokenService.genAccessToken(memberUser1);

        assertThat(accessToken).isNotBlank();
        System.out.println("accessToken = " + accessToken);

        assertThat(decodePayloadPart(accessToken))
                .contains("\"id\":%d".formatted(memberUser1.getId()))
                .contains("\"username\":\"user1\"")
                .contains("\"name\":\"유저1\"")
                // 비밀 정보는 들어 있으면 안 된다
                .doesNotContain("password")
                .doesNotContain("apiKey");
    }

    @Test
    @DisplayName("Ut.jwt.isValid, Ut.jwt.payload: 진짜 토큰이면 내용을 꺼낸다")
    void t5() {
        Map<String, Object> payload = Map.of("name", "Paul", "age", 23);
        String jwt = Ut.jwt.toString(secret, expireSeconds, payload);

        assertThat(Ut.jwt.isValid(secret, jwt)).isTrue();
        // 꺼낸 내용에는 우리가 넣은 값 + JWT 기본 항목(iat 발행시각, exp 만료시각)이 들어 있다
        assertThat(Ut.jwt.payload(secret, jwt))
                .containsAllEntriesOf(payload)
                .containsKeys("iat", "exp");
    }

    @Test
    @DisplayName("Ut.jwt.isValid: 내용을 바꾼 토큰, 다른 키로 서명한 토큰, 만료된 토큰은 가짜")
    void t6() {
        String jwt = Ut.jwt.toString(secret, expireSeconds, Map.of("id", 3, "username", "user1"));
        String[] parts = jwt.split("\\.");

        // 1) 위조: 내용만 admin으로 바꾸고 원래 서명을 그대로 붙임 -> 서명이 안 맞는다
        String fakePayloadPart = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"id\":2,\"username\":\"admin\"}".getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + fakePayloadPart + "." + parts[2];
        assertThat(Ut.jwt.isValid(secret, forged)).isFalse();
        assertThat(Ut.jwt.payload(secret, forged)).isNull();

        // 2) 다른 시크릿 키로 서명한 토큰 -> 우리 키로는 서명 확인 실패
        String otherSecret = "zyxwvutsrqponmlkjihgfedcba0987654321zyxwvutsrqponmlkjihgfedcba0987654321";
        String signedByOther = Ut.jwt.toString(otherSecret, expireSeconds, Map.of("id", 3, "username", "user1"));
        assertThat(Ut.jwt.isValid(secret, signedByOther)).isFalse();

        // 3) 만료: 수명을 -1초로 만들면 만들자마자 만료된 토큰
        String expired = Ut.jwt.toString(secret, -1, Map.of("id", 3, "username", "user1"));
        assertThat(Ut.jwt.isValid(secret, expired)).isFalse();

        // 4) JWT 모양이 아닌 문자열
        assertThat(Ut.jwt.isValid(secret, "not-a-jwt")).isFalse();
    }

    @Test
    @DisplayName("authTokenService.payload(accessToken): 회원 id, username, name을 꺼내고, 가짜면 null")
    void t7() {
        Member memberUser1 = memberService.findByUsername("user1").get();
        String accessToken = authTokenService.genAccessToken(memberUser1);

        Map<String, Object> parsedPayload = authTokenService.payload(accessToken);

        assertThat(parsedPayload)
                .containsAllEntriesOf(
                        Map.of(
                                "id", memberUser1.getId(),
                                "username", memberUser1.getUsername(),
                                "name", memberUser1.getName()
                        )
                );

        assertThat(authTokenService.payload(accessToken + "x")).isNull();
    }

    @Test
    @DisplayName("authTokenService.payload: 서명은 맞아도 name이 빠진 옛날 모양 토큰은 null")
    void t9() {
        // name을 넣기 전(034까지) 방식으로 발급된 토큰: 우리 키로 서명했으니 진짜이긴 하다
        String oldStyleToken = Ut.jwt.toString(secret, expireSeconds, Map.of("id", 3, "username", "user1"));

        assertThat(Ut.jwt.isValid(secret, oldStyleToken)).isTrue();
        // 하지만 필요한 항목(name)이 없으므로 쓸 수 없는 토큰으로 본다 -> Rq는 apiKey로 확인하러 간다
        assertThat(authTokenService.payload(oldStyleToken)).isNull();
    }

    @Test
    @DisplayName("accessToken 수명은 설정 파일의 값(20분)이다")
    void t8() {
        assertThat(expireSeconds).isEqualTo(60 * 20);

        Member memberUser1 = memberService.findByUsername("user1").get();
        String accessToken = authTokenService.genAccessToken(memberUser1);

        // iat(발행 시각)과 exp(만료 시각)은 초 단위 -> 차이가 곧 수명
        Map<String, Object> rawPayload = Ut.jwt.payload(secret, accessToken);
        long iat = ((Number) rawPayload.get("iat")).longValue();
        long exp = ((Number) rawPayload.get("exp")).longValue();

        assertThat(exp - iat).isEqualTo(expireSeconds);
    }

    // JWT의 가운데 조각(내용)을 사람이 읽을 수 있는 JSON 문자열로 바꾼다
    private String decodePayloadPart(String jwt) {
        String payloadPart = jwt.split("\\.")[1];
        return new String(Base64.getUrlDecoder().decode(payloadPart), StandardCharsets.UTF_8);
    }
}
