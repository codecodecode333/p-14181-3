package com.back.domain.member.member.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AuthTokenServiceTest {
    @Autowired
    private AuthTokenService authTokenService;

    // 서명용 시크릿 키: 서버만 알아야 하는 비밀 값 (HS256은 최소 32바이트 = 256비트 이상이어야 한다)
    private final String secret = "abcdefghijklmnopqrstuvwxyz1234567890abcdefghijklmnopqrstuvwxyz1234567890";
    // 토큰 수명: 1년
    private final int expireSeconds = 60 * 60 * 24 * 365;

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
}
