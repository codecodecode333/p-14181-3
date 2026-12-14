package com.back.domain.member.member.controller;

import com.back.domain.member.member.dto.MemberDto;
import com.back.domain.member.member.dto.MemberWithUsernameDto;
import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
@Tag(name = "ApiV1MemberController", description = "API 회원 컨트롤러")
@SecurityRequirement(name = "bearerAuth") // Swagger의 Authorize 버튼에 넣은 값을 이 컨트롤러 요청에 붙인다
public class ApiV1MemberController {
    private final MemberService memberService;
    private final Rq rq;


    public record MemberJoinReqBody(
            @NotBlank
            @Size(min = 2, max = 30)
            String username,
            @NotBlank
            @Size(min = 4, max = 30)
            String password,
            @NotBlank
            @Size(min = 2, max = 30)
            String name
    ) {
    }

    @PostMapping
    @Transactional
    @Operation(summary = "회원가입")
    public RsData<MemberDto> join(
            @RequestBody @Valid MemberJoinReqBody reqBody
    ) {
        Member member = memberService.join(
                reqBody.username(),
                reqBody.password(),
                reqBody.name()
        );

        return new RsData<>(
                "201-1",
                "%s님 환영합니다. 회원가입이 완료되었습니다.".formatted(member.getName()),
                new MemberDto(member)
        );
    }


    // 로그인은 형식(길이) 검사 없이 빈 값만 막는다.
    // 길이 규칙은 가입할 때 지키게 하는 것이고, 규칙이 바뀌어도 기존 회원은 로그인할 수 있어야 하므로.
    public record MemberLoginReqBody(
            @NotBlank
            String username,
            @NotBlank
            String password
    ) {
    }

    // apiKey는 MemberDto에 넣지 않고 따로 담는다.
    // MemberDto는 다른 응답에서도 쓰이지만, apiKey는 본인 확인을 마친 로그인 응답에서만 내보내야 하므로.
    public record MemberLoginResBody(
            MemberDto item,
            String apiKey,
            String accessToken
    ) {
    }

    @PostMapping("/login")
    @Transactional(readOnly = true)
    @Operation(summary = "로그인")
    public RsData<MemberLoginResBody> login(
            @RequestBody @Valid MemberLoginReqBody reqBody
    ) {
        // 없는 아이디와 틀린 비밀번호를 같은 응답으로 처리한다.
        // 구분해서 알려주면 "이 아이디는 가입돼 있다"는 정보가 새어 나가기 때문.
        // 1) 아이디로 회원 찾기 (없으면 빈 Optional)
        // 2) 비밀번호가 맞을 때만 남기기 (DB에는 암호화된 값이 있으므로 equals가 아니라 matches)
        // 3) 남은 게 없으면 401
        Member member = memberService.findByUsername(reqBody.username())
                .filter(m -> memberService.matchesPassword(m, reqBody.password()))
                .orElseThrow(() -> new ServiceException("401-1", "아이디 또는 비밀번호가 일치하지 않습니다."));

        // 브라우저용: apiKey를 HttpOnly 쿠키로도 내려준다. (이후 요청마다 브라우저가 자동으로 붙임)
        // 본문의 apiKey도 계속 준다: Postman이나 앱은 쿠키 대신 Authorization 헤더를 쓰기 때문.
        rq.setCookie("apiKey", member.getApiKey());

        // accessToken(JWT, 수명 20분)도 발급해서 본문과 쿠키 양쪽으로 준다.
        // apiKey는 앞으로도 계속 쓴다: accessToken이 만료됐을 때 다시 발급받는 데 필요하다.
        String accessToken = memberService.genAccessToken(member);
        rq.setCookie("accessToken", accessToken);

        return new RsData<>(
                "200-1",
                "%s님 환영합니다.".formatted(member.getName()),
                new MemberLoginResBody(
                        new MemberDto(member),
                        member.getApiKey(),
                        accessToken
                )
        );
    }


    // 로그아웃 = 브라우저에 있는 apiKey, accessToken 쿠키 지우기
    // - HttpOnly 쿠키는 화면의 JS가 지울 수 없어서, 서버가 "지워라"는 응답을 보내 줘야 한다.
    // - DELETE: "로그인 상태(쿠키)를 없앤다"는 뜻
    // - 인증은 받지 않는다: 이미 키가 틀렸거나 만료된 사람도 쿠키는 지울 수 있어야 하므로
    @DeleteMapping("/logout")
    @Operation(summary = "로그아웃")
    public RsData<Void> logout() {
        rq.deleteCookie("apiKey");
        rq.deleteCookie("accessToken");

        return new RsData<>(
                "200-1",
                "로그아웃 되었습니다."
        );
    }


    // 내 정보: "지금 로그인한 사람이 누구인가?"를 화면이 서버에 묻는 API
    // - 조회이므로 GET, 주소의 me(나)도 명사
    // - 인증만 하면 끝 (요청을 보낸 사람 = 정보의 주인이므로 인가가 필요 없다)
    // - 응답은 RsData로 감싸지 않고 회원 정보만 준다. (다른 조회 API와 같은 방식)
    //   화면은 페이지를 열 때마다 이 API로 로그인 여부를 확인하는데, 성공이면 회원 정보만 있으면 된다.
    //   실패(401)는 여전히 RsData 모양(resultCode, msg)으로 온다.
    // - 본인이므로 username(로그인 아이디)은 보여 준다. apiKey, password는 여전히 내보내지 않는다.
    @GetMapping("/me")
    @Transactional(readOnly = true)
    @Operation(summary = "내 정보")
    public MemberWithUsernameDto me() {
        // 내 정보는 토큰이 아니라 DB에서 읽는다.
        // - 토큰 속 이름은 발급 시점의 값이라, 그 뒤에 이름을 바꿨다면 최대 20분 동안 옛 이름이다.
        // - 내 정보처럼 "지금 값"이 보장되어야 하는 화면은 토큰에 기대면 안 된다. (가입일 등 토큰에 없는 값도 있다)
        Member actor = memberService.findById(rq.getActor().getId()).get();

        return new MemberWithUsernameDto(actor);
    }
}
