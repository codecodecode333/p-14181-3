package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.repository.MemberRepository;
import com.back.global.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MemberService {
    private final MemberRepository memberRepository;
    // 토큰 일은 AuthTokenService가 하지만, 바깥(컨트롤러, 인증 필터)은 MemberService 하나만 통해서 부른다.
    private final AuthTokenService authTokenService;
    private final PasswordEncoder passwordEncoder;

    public long count() {
        return memberRepository.count();
    }

    public Member join(String username, String password, String name) {
        // 가입 규칙: 어느 경로(API, 샘플 데이터 등)로 가입하든 반드시 지켜져야 하므로 서비스에 둔다.
        if (findByUsername(username).isPresent())
            throw new ServiceException("409-1", "이미 존재하는 아이디입니다.");

        // 비밀번호는 암호화해서 저장한다. (DB가 털려도 원래 비밀번호는 알 수 없게)
        // 여기(서비스)에서 하는 이유: 어느 경로(API, 샘플 데이터)로 가입하든 빠짐없이 암호화되도록
        Member member = new Member(username, passwordEncoder.encode(password), name);

        return memberRepository.save(member);
    }

    // 입력한 비밀번호가 이 회원의 (암호화된) 비밀번호와 일치하는가?
    // 암호화된 값은 되돌릴 수 없으므로 equals가 아니라 passwordEncoder.matches로 비교한다.
    public boolean matchesPassword(Member member, String rawPassword) {
        return passwordEncoder.matches(rawPassword, member.getPassword());
    }

    public Optional<Member> findByUsername(String username) {
        return memberRepository.findByUsername(username);
    }

    public Optional<Member> findByApiKey(String apiKey) {
        return memberRepository.findByApiKey(apiKey);
    }

    public String genAccessToken(Member member) {
        return authTokenService.genAccessToken(member);
    }

    // accessToken에서 회원 정보(id, username) 꺼내기. 가짜·만료면 null
    public Map<String, Object> payload(String accessToken) {
        return authTokenService.payload(accessToken);
    }

    public Optional<Member> findById(int id) {
        return memberRepository.findById(id);
    }

    public List<Member> findAll() {
        return memberRepository.findAll();
    }
}
