package com.back.global.rq;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

// Rq(Request): "지금 들어온 요청"에 관한 일을 대신 처리해 주는 도우미.
// 여러 컨트롤러에 반복되던 코드를 모아 두는 곳이다. (서비스는 Rq를 쓰지 않는다: HTTP 사정은 몰라야 하므로)
//
// @RequestScope 없이 앱 전체에 1개(싱글톤)여도 안전한 이유:
// - Rq는 요청마다 달라지는 값을 자기 필드에 저장하지 않는다. (필요할 때마다 req에게 묻는다)
// - req는 진짜 요청서가 아니라 "지금 이 스레드가 처리 중인 요청서"를 찾아 주는 대역(프록시)이다.
// 주의: 여기에 private Member actor; 같은 필드를 두고 값을 저장하면, 모든 요청이 같은 칸을 같이 써서
//       A의 요청이 B로 인증되는 사고가 난다.
//       요청마다 기억할 값은 요청 속성(req.setAttribute)에 둔다. 요청 속성은 그 요청 하나에만 딸려 있다. (getActor 참고)
@Component
@RequiredArgsConstructor
public class Rq {
    // 이번 요청의 인증 결과(회원)를 기억해 두는 요청 속성 이름
    private static final String ACTOR_ATTRIBUTE_NAME = "rq.actor";

    private final MemberService memberService;
    private final HttpServletRequest req; // 대역: 부를 때마다 "지금 요청"의 요청서(주소, 헤더, 바디)로 연결된다
    private final HttpServletResponse resp; // 대역: 부를 때마다 "지금 요청"의 응답서로 연결된다 (req와 같은 원리)

    // "이 요청을 보낸 회원은 누구인가?" = 인증
    // (인가 = "이 글을 수정해도 되나?"는 대상마다 다르므로 각 엔티티가 판단한다. 예: post.checkActorCanModify)
    // 인증 정보를 찾는 곳: Authorization 헤더(Postman, 앱) -> 쿠키(브라우저)
    //   헤더 모양: "Bearer {apiKey}" 또는 "Bearer {apiKey} {accessToken}"
    // 회원을 확인하는 순서: accessToken(서명만 확인) -> 없거나 가짜·만료면 apiKey(DB 조회)
    //   apiKey는 필수, accessToken은 선택
    //   보낸 accessToken이 가짜·만료였다면 새 accessToken을 발급해 응답(쿠키, Authorization 헤더)에 싣는다.
    // 인증 실패는 모두 401(= 누구인지 증명이 없거나 틀림). 끝번호로 이유를 구분한다.
    //   401-1 인증 정보 없음 / 401-2 Bearer 형식 아님 / 401-3 틀린 apiKey
    // getActor는 "인증 순서"만 이야기한다. 헤더·쿠키를 안전하게 꺼내는 방법은 아래 도우미 메서드가 맡는다.
    //
    // 한 요청 안에서 여러 번 불려도 인증은 한 번만 한다. (보통 필터에서 한 번, 컨트롤러에서 한 번 불린다)
    // -> 두 번째부터는 기억해 둔 회원을 돌려준다. DB 조회, 토큰 재발급(Set-Cookie)이 두 번 일어나지 않는다.
    public Member getActor() {
        if (req.getAttribute(ACTOR_ATTRIBUTE_NAME) instanceof Member actor) return actor;

        String apiKey;
        String accessToken;

        // 1) Authorization 헤더 먼저: 보내는 쪽이 "일부러" 넣은 것이므로 우선한다.
        String authorization = getHeader("Authorization", ""); // 없으면 "" (null이 오지 않는다)

        if (!authorization.isBlank()) {
            // 헤더가 있는데 모양이 틀리면 쿠키로 넘어가지 않고 바로 실패시킨다.
            // (조용히 쿠키로 넘어가면 잘못 보낸 걸 알아챌 수 없다)
            if (!authorization.startsWith("Bearer "))
                throw new ServiceException("401-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

            // 띄어쓰기로 최대 3조각: [0] Bearer, [1] apiKey, [2] accessToken(없을 수도 있음)
            String[] authorizationBits = authorization.split(" ", 3);
            apiKey = authorizationBits[1];
            accessToken = authorizationBits.length == 3 ? authorizationBits[2] : "";
        } else {
            // 2) 헤더가 없으면 쿠키: 브라우저가 "자동으로" 붙인 것
            apiKey = getCookieValue("apiKey", "");
            accessToken = getCookieValue("accessToken", "");
        }

        // 3) apiKey는 필수: 없으면 로그인 안 한 사람
        if (apiKey.isBlank())
            throw new ServiceException("401-1", "로그인 후 이용해주세요.");

        // 4) accessToken이 있고 진짜(서명 일치, 만료 전)면 그 안의 id로 회원을 찾는다.
        Member member = null;
        boolean isAccessTokenExists = !accessToken.isBlank();
        boolean isAccessTokenValid = false;

        if (isAccessTokenExists) {
            Map<String, Object> payload = memberService.payload(accessToken);

            if (payload != null) {
                int id = (int) payload.get("id");
                String username = (String) payload.get("username");
                String name = (String) payload.get("name");

                // DB 조회 없이 토큰 내용만으로 회원 객체를 만든다. (서명이 맞으니 내용을 믿어도 된다)
                // -> 인증을 위한 SELECT가 사라진다. 대신 이 객체에는 토큰에 담긴 id, username, name만 있다.
                member = new Member(id, username, name);
                isAccessTokenValid = true;
            }
        }

        // 5) accessToken이 없거나 가짜·만료면 apiKey로 확인 (DB 조회)
        if (member == null)
            member = memberService.findByApiKey(apiKey)
                    .orElseThrow(() -> new ServiceException("401-3", "API 키가 유효하지 않습니다."));

        // 6) accessToken을 보냈는데 쓸 수 없었다면(만료·가짜), apiKey로 확인한 회원에게 새 accessToken을 발급한다.
        //    = apiKey가 리프레시 토큰 역할. 다음 요청부터는 새 accessToken으로 다시 DB 없이 인증된다.
        if (isAccessTokenExists && !isAccessTokenValid) {
            String newAccessToken = memberService.genAccessToken(member);

            setCookie("accessToken", newAccessToken);   // 브라우저: 쿠키가 자동으로 바뀐다
            setHeader("Authorization", newAccessToken); // 앱, Postman: 응답 헤더에서 꺼내 다음 요청에 쓴다
        }

        // 7) 이번 요청 동안 기억해 둔다. (실패하면 예외가 나서 여기까지 오지 않으므로, 성공한 결과만 기억된다)
        req.setAttribute(ACTOR_ATTRIBUTE_NAME, member);

        return member;
    }

    // 헤더 값 꺼내기. 없거나 빈 값이면 defaultValue.
    // Optional = "있을 수도, 없을 수도 있는 값"을 담는 상자 (009 로그인의 findByUsername().filter().orElseThrow()와 같은 모양)
    // public: 인증 필터도 "인증 정보를 보냈는가?"를 확인할 때 쓴다.
    public String getHeader(String name, String defaultValue) {
        return Optional
                .ofNullable(req.getHeader(name))          // null이면 빈 상자
                .filter(headerValue -> !headerValue.isBlank()) // 빈 값이면 버리기
                .orElse(defaultValue);                    // 상자가 비었으면 기본값
    }

    // 응답 헤더에 값을 싣는다. (쿠키를 쓰지 않는 클라이언트에게 값을 돌려줄 때)
    private void setHeader(String name, String value) {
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
