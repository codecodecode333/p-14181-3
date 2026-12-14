package com.back.domain.member.member.dto;

import com.back.domain.member.member.entity.Member;

import java.time.LocalDateTime;

// MemberDto + username(로그인 아이디)
// - MemberDto는 글·댓글 작성자처럼 "누구나 보는" 곳에도 실리므로 username을 넣지 않는다.
//   (아이디가 공개되면 비밀번호만 맞히면 되므로, 무작위 로그인 시도에 유리해진다)
// - 이 DTO는 username을 봐도 되는 사람에게만 준다: 본인(내 정보), 관리자(회원 관리)
// - password, apiKey는 여기에도 절대 넣지 않는다.
public record MemberWithUsernameDto(
        int id,
        LocalDateTime createDate,
        LocalDateTime modifyDate,
        String username,
        String name
) {
    public MemberWithUsernameDto(Member member) {
        this(
                member.getId(),
                member.getCreateDate(),
                member.getModifyDate(),
                member.getUsername(),
                member.getName()
        );
    }
}
