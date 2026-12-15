package com.back.global.rq;

import com.back.domain.member.member.entity.Member;
import com.back.global.exception.ServiceException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;

// Rq(Request): "지금 들어온 요청"에 관한 일을 대신 처리해 주는 도우미.
// 여러 컨트롤러에 반복되던 코드를 모아 두는 곳이다. (서비스는 Rq를 쓰지 않는다: HTTP 사정은 몰라야 하므로)
//
// @RequestScope 없이 앱 전체에 1개(싱글톤)여도 안전한 이유:
// - Rq는 요청마다 달라지는 값을 자기 필드에 저장하지 않는다. (필요할 때마다 req에게 묻는다)
// - req는 진짜 요청서가 아니라 "지금 이 스레드가 처리 중인 요청서"를 찾아 주는 대역(프록시)이다.
// 주의: 여기에 private Member actor; 같은 필드를 두고 값을 저장하면, 모든 요청이 같은 칸을 같이 써서
//       A의 요청이 B로 인증되는 사고가 난다.
//       요청마다 기억할 값은 요청 속성(req.setAttribute)에 둔다. 요청 속성은 그 요청 하나에만 딸려 있다. (setActor 참고)
@Component
@RequiredArgsConstructor
public class Rq {
    // 이번 요청의 인증 결과(회원)를 기억해 두는 요청 속성 이름
    private static final String ACTOR_ATTRIBUTE_NAME = "rq.actor";

    private final HttpServletRequest req; // 대역: 부를 때마다 "지금 요청"의 요청서(주소, 헤더, 바디)로 연결된다
    private final HttpServletResponse resp; // 대역: 부를 때마다 "지금 요청"의 응답서로 연결된다 (req와 같은 원리)

    // "이 요청을 보낸 회원은 누구인가?"
    // 인증은 CustomAuthenticationFilter가 컨트롤러 전에 이미 했다. 여기서는 그 결과를 꺼내기만 한다.
    // (인가 = "이 글을 수정해도 되나?"는 대상마다 다르므로 각 엔티티가 판단한다. 예: post.checkActorCanModify)
    // 로그인이 필요한 API는 SecurityConfig가 지키므로, 그런 API의 컨트롤러에서 부르면 항상 회원이 있다.
    // 그래도 없다면(예: 로그인 없이 허용한 API에서 실수로 부름) null을 돌려주지 않고 401로 분명하게 실패시킨다.
    public Member getActor() {
        if (req.getAttribute(ACTOR_ATTRIBUTE_NAME) instanceof Member actor) return actor;

        throw new ServiceException("401-1", "로그인 후 이용해주세요.");
    }

    // 인증 필터가 인증에 성공하면 회원을 여기에 맡겨 둔다. (요청 속성: 이 요청 하나에만 딸린 칸)
    public void setActor(Member actor) {
        req.setAttribute(ACTOR_ATTRIBUTE_NAME, actor);
    }

    // 헤더 값 꺼내기. 없거나 빈 값이면 defaultValue.
    // Optional = "있을 수도, 없을 수도 있는 값"을 담는 상자 (009 로그인의 findByUsername().filter().orElseThrow()와 같은 모양)
    // public: 인증 필터가 apiKey, accessToken을 꺼낼 때 쓴다.
    public String getHeader(String name, String defaultValue) {
        return Optional
                .ofNullable(req.getHeader(name))          // null이면 빈 상자
                .filter(headerValue -> !headerValue.isBlank()) // 빈 값이면 버리기
                .orElse(defaultValue);                    // 상자가 비었으면 기본값
    }

    // 응답 헤더에 값을 싣는다. (쿠키를 쓰지 않는 클라이언트에게 값을 돌려줄 때)
    // public: 인증 필터가 새로 발급한 accessToken을 돌려줄 때 쓴다.
    public void setHeader(String name, String value) {
        resp.setHeader(name, value);
    }

    // 쿠키 값 꺼내기. 그 이름의 쿠키가 없거나 빈 값이면 defaultValue.
    // 쿠키가 하나도 없으면 getCookies()는 빈 배열이 아니라 null -> 빈 배열로 바꿔서 null 걱정을 없앤다.
    // public: getHeader와 같은 이유
    public String getCookieValue(String name, String defaultValue) {
        return Arrays.stream(Optional.ofNullable(req.getCookies()).orElse(new Cookie[0]))
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(defaultValue);
    }

    // 응답에 쿠키를 실어 보낸다. -> 응답 헤더에 "Set-Cookie: 이름=값; Path=/; HttpOnly"가 붙는다.
    // 브라우저는 이 쿠키를 저장해 두었다가, 이후 같은 사이트로 보내는 모든 요청에 자동으로 붙인다.
    // 값이 없으면(null 또는 빈 값) "이 쿠키를 지워라"는 뜻으로 처리한다.
    public void setCookie(String name, String value) {
        if (value == null) value = "";

        Cookie cookie = new Cookie(name, value);
        // Path=/ : 모든 주소로 가는 요청에 붙는다.
        //          안 정하면 쿠키를 만든 주소의 폴더(/api/v1/members) 아래로 가는 요청에만 붙어서
        //          /api/v1/posts 요청에는 따라가지 않는다. (지울 때도 같은 Path여야 같은 쿠키로 인정된다)
        cookie.setPath("/");
        // HttpOnly : 브라우저의 JS(document.cookie)로는 읽을 수 없다.
        //            XSS로 남의 스크립트가 실행돼도 apiKey를 꺼내 갈 수 없다.
        cookie.setHttpOnly(true);

        // 값이 없으면 수명(Max-Age) 0 = 브라우저가 바로 지운다.
        if (value.isBlank()) cookie.setMaxAge(0);

        resp.addCookie(cookie);
    }

    // 쿠키 지우기. HttpOnly 쿠키는 JS가 못 건드리므로 서버만 지울 수 있다.
    // 만들기와 지우기가 Path, HttpOnly 설정을 똑같이 써야 하므로 한 곳(setCookie)에 모았다.
    public void deleteCookie(String name) {
        setCookie(name, null);
    }
}
