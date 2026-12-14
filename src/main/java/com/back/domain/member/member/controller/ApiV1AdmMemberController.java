package com.back.domain.member.member.controller;

import com.back.domain.member.member.dto.MemberWithUsernameDto;
import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 관리자용 API는 주소를 /api/v1/adm/... 으로 따로 둔다.
// - 같은 "회원"이라도 일반 사용자 API와 관리자 API는 보여 주는 정보와 권한이 다르다.
// - 주소가 나뉘어 있으면 "adm 아래는 관리자만"처럼 한 번에 규칙을 걸기 쉽다.
@RestController
@RequestMapping("/api/v1/adm/members")
@RequiredArgsConstructor
@Tag(name = "ApiV1AdmMemberController", description = "관리자용 API 회원 컨트롤러")
@SecurityRequirement(name = "bearerAuth")
public class ApiV1AdmMemberController {
    private final MemberService memberService;
    private final Rq rq;

    // 조회 API는 RsData로 감싸지 않고 데이터만 준다. (글 다건·단건조회와 같은 방식)
    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "다건조회")
    public List<MemberWithUsernameDto> getItems() {
        checkActorIsAdmin();

        List<Member> members = memberService.findAll();

        return members.stream()
                .map(MemberWithUsernameDto::new)
                .toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "단건조회")
    public MemberWithUsernameDto getItem(
            @PathVariable int id
    ) {
        checkActorIsAdmin();

        Member member = memberService.findById(id).get(); // 없으면 NoSuchElementException -> 404-1

        return new MemberWithUsernameDto(member);
    }

    // 1) 로그인 안 했으면 rq.getActor()가 401
    // 2) 로그인은 했지만 관리자가 아니면 403 (누구인지는 알지만, 이 일을 할 권한이 없음)
    private void checkActorIsAdmin() {
        Member actor = rq.getActor();

        if (!actor.isAdmin())
            throw new ServiceException("403-1", "권한이 없습니다.");
    }
}
