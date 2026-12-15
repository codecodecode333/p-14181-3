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
    // 내용에는 "누구인지"를 알 수 있는 정보(id, username)와, 응답에 자주 쓰이는 이름(name)을 넣는다.
    // - name을 넣으면 글/댓글 작성 응답에 작성자 이름을 쓰려고 DB를 읽지 않아도 된다.
    // - 항목이 늘수록 토큰이 길어지고(요청마다 전송), 토큰 속 값은 발급 시점 값이라 오래될 수 있으니 꼭 필요한 것만.
    // (JWT 내용은 누구나 읽을 수 있으므로 비밀번호, apiKey 같은 비밀은 넣지 않는다)
    String genAccessToken(Member member) {
        int id = member.getId();
        String username = member.getUsername();
        String name = member.getName();

        return Ut.jwt.toString(
                secret,
                expireSeconds,
                Map.of("id", id, "username", username, "name", name)
        );
    }

    // accessToken에서 회원 정보(id, username, name) 꺼내기. 위조·만료 등으로 유효하지 않으면 null
    // (iat, exp 같은 JWT 기본 항목은 빼고, 우리가 넣은 것만 돌려준다)
    Map<String, Object> payload(String accessToken) {
        Map<String, Object> parsedPayload = Ut.jwt.payload(secret, accessToken);

        if (parsedPayload == null) return null;

        // 서명은 맞지만 필요한 항목이 빠진 토큰(예: name을 넣기 전에 발급된 토큰)도 쓸 수 없는 토큰으로 본다.
        // -> null을 돌려주면 인증 필터가 apiKey로 확인하러 간다. (그냥 꺼내면 null 때문에 500 에러가 난다)
        if (!(parsedPayload.get("id") instanceof Integer id)) return null;
        if (!(parsedPayload.get("username") instanceof String username)) return null;
        if (!(parsedPayload.get("name") instanceof String name)) return null;

        return Map.of("id", id, "username", username, "name", name);
    }
}
