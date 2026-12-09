package com.back.domain.post.post.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.domain.post.post.dto.PostDto;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
import com.back.global.exception.ServiceException;
import com.back.global.rsData.RsData;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
@Validated
@Tag(name = "ApiV1PostController", description = "API 글 컨트롤러")
public class ApiV1PostController {
    private final PostService postService;
    private final MemberService memberService;

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "다건 조회")
    public List<PostDto> getItems() {
        List<Post> items = postService.findAll();

        return items
                .stream()
                .map(PostDto::new)
                .toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "단건 조회")
    public PostDto getItem(
            @PathVariable int id
    ) {
        Post post = postService.findById(id).get();

        return new PostDto(post);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @Operation(summary = "삭제")
    public RsData<Void> delete(
            @PathVariable int id,
            @RequestHeader("Authorization") String authorization
    ) {
        // 1) 인증: 누구냐? (글 작성과 같은 코드를 복사 - 012에서 Rq로 모을 예정)
        if (!authorization.startsWith("Bearer "))
            throw new ServiceException("400-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

        String apiKey = authorization.substring("Bearer ".length());

        Member actor = memberService.findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 apiKey 입니다."));

        // 2) 대상 찾기
        Post post = postService.findById(id).get();

        // 3) 인가: 본인 글이냐? apiKey가 아니라 "사람(id)"끼리 비교한다.
        if (actor.getId() != post.getAuthor().getId())
            throw new ServiceException("403-1", "글 삭제 권한이 없습니다.");

        postService.delete(post);

        return new RsData<>(
                "200-1",
                "%d번 글이 삭제되었습니다.".formatted(id)
        );
    }


    public record PostWriteReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String title,
            @NotBlank
            @Size(min = 2, max = 5000)
            String content
    ) {
    }

    @PostMapping
    @Transactional
    @Operation(summary = "작성")
    public RsData<PostDto> write(
            @RequestBody @Valid PostWriteReqBody reqBody,
            @RequestHeader("Authorization") String authorization // 예: "Bearer 8f3a2c1e-..."
    ) {
        // 헤더 모양 확인: "Bearer "(띄어쓰기 포함 7글자)로 시작해야 한다.
        if (!authorization.startsWith("Bearer "))
            throw new ServiceException("400-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

        // 앞의 "Bearer "를 잘라내면 apiKey만 남는다.
        String apiKey = authorization.substring("Bearer ".length());

        Member actor = memberService.findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 apiKey 입니다."));

        Post post = postService.write(actor, reqBody.title, reqBody.content);

        return new RsData<>(
                "201-1",
                "%d번 글이 작성되었습니다.".formatted(post.getId()),
                new PostDto(post)
        );
    }


    public record PostModifyReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String title,
            @NotBlank
            @Size(min = 2, max = 5000)
            String content
    ) {
    }

    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "수정")
    public RsData<Void> modify(
            @PathVariable int id,
            @RequestBody @Valid PostModifyReqBody reqBody,
            @RequestHeader("Authorization") String authorization
    ) {
        // 1) 인증: 누구냐? (글 작성과 같은 코드를 복사 - 012에서 Rq로 모을 예정)
        if (!authorization.startsWith("Bearer "))
            throw new ServiceException("400-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

        String apiKey = authorization.substring("Bearer ".length());

        Member actor = memberService.findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 apiKey 입니다."));

        // 2) 대상 찾기
        Post post = postService.findById(id).get();

        // 3) 인가: 본인 글이냐? apiKey가 아니라 "사람(id)"끼리 비교한다.
        //    post.getAuthor()는 LAZY 대역(프록시)일 수 있지만, getId()는 대역도 정확히 알려준다.
        if (actor.getId() != post.getAuthor().getId())
            throw new ServiceException("403-1", "글 수정 권한이 없습니다.");

        postService.modify(post, reqBody.title, reqBody.content);

        return new RsData<>(
                "200-1",
                "%d번 글이 수정되었습니다.".formatted(post.getId())
        );
    }
}