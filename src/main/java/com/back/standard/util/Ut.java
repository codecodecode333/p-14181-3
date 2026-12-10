package com.back.standard.util;

import io.jsonwebtoken.ClaimsBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

// Ut(Util): 어느 도메인에도 속하지 않는 범용 도구 모음
// Ut.jwt.toString(...)처럼 "분류.기능"으로 읽히게 하려고 안쪽 클래스 이름을 소문자(jwt)로 지었다.
public class Ut {
    public static class jwt {
        // 내용(body)을 담고, 시크릿 키로 서명하고, expireSeconds 뒤에 만료되는 JWT 문자열을 만든다.
        public static String toString(String secret, int expireSeconds, Map<String, Object> body) {
            // 1) 내용(payload) 채우기
            ClaimsBuilder claimsBuilder = Jwts.claims();
            for (Map.Entry<String, Object> entry : body.entrySet()) {
                claimsBuilder.add(entry.getKey(), entry.getValue());
            }

            // 2) 발행 시각, 만료 시각
            Date issuedAt = new Date();
            Date expiration = new Date(issuedAt.getTime() + 1000L * expireSeconds);

            // 3) 시크릿 키로 서명해서 "헤더.내용.서명" 문자열로
            SecretKey secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));

            return Jwts.builder()
                    .claims(claimsBuilder.build())
                    .issuedAt(issuedAt)
                    .expiration(expiration)
                    .signWith(secretKey)
                    .compact();
        }
    }
}
