package com.back.global.rq;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

// Rq(Request): "지금 들어온 요청"에 관한 일을 대신 처리해 주는 도우미.
// 여러 컨트롤러에 반복되던 코드를 모아 두는 곳이다. (서비스는 Rq를 쓰지 않는다: HTTP 사정은 몰라야 하므로)
@Component
@RequestScope // 요청마다 1개씩 만들어지고, 요청이 끝나면 사라진다.
@RequiredArgsConstructor
public class Rq {
    private final MemberService memberService;
    private final HttpServletRequest req; // 이번 요청의 요청서 (주소, 헤더, 바디)

    // "이 요청을 보낸 회원은 누구인가?" = 인증
    // (인가 = "이 글을 수정해도 되나?"는 대상마다 다르므로 각 컨트롤러에 남긴다)
    public Member getActor() {
        // 1) 헤더 꺼내기: 없으면 null
        String authorization = req.getHeader("Authorization");

        if (authorization == null || authorization.isBlank())
            throw new ServiceException("400-1", "Authorization 헤더가 없습니다.");

        // 2) 모양 확인: "Bearer "(띄어쓰기 포함 7글자)로 시작해야 한다.
        if (!authorization.startsWith("Bearer "))
            throw new ServiceException("400-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

        // 3) apiKey 잘라내기
        String apiKey = authorization.substring("Bearer ".length());

        // 4) 회원 찾기
        return memberService.findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 apiKey 입니다."));
    }
}
