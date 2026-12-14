package com.back.domain.post.post.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.post.service.PostService;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/adm/posts")
@RequiredArgsConstructor
@Tag(name = "ApiV1AdmPostController", description = "관리자용 API 글 컨트롤러")
@SecurityRequirement(name = "bearerAuth")
public class ApiV1AdmPostController {
    private final PostService postService;
    private final Rq rq;


    // 통계 응답: 지금은 전체 글 수(all)만. 나중에 "오늘 쓴 글 수" 같은 값이 생기면 칸만 늘리면 된다.
    // (숫자 하나만 달랑 응답하지 않고 이름 붙은 칸에 담는 이유)
    public record AdmPostCountResBody(
            long all
    ) {
    }

    @GetMapping("/count")
    @Transactional(readOnly = true)
    @Operation(summary = "글 개수")
    public AdmPostCountResBody count() {
        checkActorIsAdmin();

        return new AdmPostCountResBody(
                postService.count()
        );
    }

    // ApiV1AdmMemberController와 같은 검사: 로그인 안 했으면 401, 관리자가 아니면 403
    private void checkActorIsAdmin() {
        Member actor = rq.getActor();

        if (!actor.isAdmin())
            throw new ServiceException("403-1", "권한이 없습니다.");
    }
}
