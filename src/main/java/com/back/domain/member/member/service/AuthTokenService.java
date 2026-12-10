package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.standard.util.Ut;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

// 인증 토큰(accessToken, JWT)을 만들고 읽는 일을 맡는 서비스
// - apiKey: DB에 저장된 값과 비교해야 진짜인지 안다 -> 요청마다 DB 조회
// - accessToken(JWT): 서버만 아는 시크릿 키로 서명되어 있어서, 서명만 확인하면 위조 여부를 안다 -> DB 조회 불필요
// 메서드에 public이 없는 이유: 같은 패키지(MemberService)에서만 부르게 해서, 토큰 일의 입구를 MemberService 하나로 모은다.
@Service
public class AuthTokenService {
    // 서명용 시크릿 키, accessToken 수명은 설정 파일(application.yaml의 custom.*)에서 받는다.
    // -> 코드를 안 고치고 환경(개발/운영)마다 다른 값을 넣을 수 있다.
    @Value("${custom.jwt.secretKey}")
    private String secret;
    @Value("${custom.accessToken.expirationSeconds}")
    private int expireSeconds;

    // 회원의 accessToken 만들기
    // 내용에는 "누구인지"를 알 수 있는 최소 정보(id, username)만 넣는다.
    // (JWT 내용은 누구나 읽을 수 있으므로 비밀번호, apiKey 같은 비밀은 넣지 않는다)
    String genAccessToken(Member member) {
        int id = member.getId();
        String username = member.getUsername();

        return Ut.jwt.toString(
                secret,
                expireSeconds,
                Map.of("id", id, "username", username)
        );
    }

    // accessToken에서 회원 정보(id, username) 꺼내기. 위조·만료 등으로 유효하지 않으면 null
    // (iat, exp 같은 JWT 기본 항목은 빼고, 우리가 넣은 것만 돌려준다)
    Map<String, Object> payload(String accessToken) {
        Map<String, Object> parsedPayload = Ut.jwt.payload(secret, accessToken);

        if (parsedPayload == null) return null;

        int id = (int) parsedPayload.get("id");
        String username = (String) parsedPayload.get("username");

        return Map.of("id", id, "username", username);
    }
}
