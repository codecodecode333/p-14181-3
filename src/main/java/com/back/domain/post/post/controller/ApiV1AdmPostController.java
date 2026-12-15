package com.back.domain.post.post.controller;

import com.back.domain.post.post.service.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 관리자 검사는 SecurityConfig가 한다. (/api/*/adm/** 는 ADMIN 역할만)
@RestController
@RequestMapping("/api/v1/adm/posts")
@RequiredArgsConstructor
@Tag(name = "ApiV1AdmPostController", description = "관리자용 API 글 컨트롤러")
@SecurityRequirement(name = "bearerAuth")
public class ApiV1AdmPostController {
    private final PostService postService;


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
        return new AdmPostCountResBody(
                postService.count()
        );
    }
}
