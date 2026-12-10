package com.back.domain.member.member.service;

import org.springframework.stereotype.Service;

// 인증 토큰(accessToken, JWT)을 만들고 읽는 일을 맡을 서비스
// - apiKey: DB에 저장된 값과 비교해야 진짜인지 안다 -> 요청마다 DB 조회
// - accessToken(JWT): 서버만 아는 시크릿 키로 서명되어 있어서, 서명만 확인하면 위조 여부를 안다 -> DB 조회 불필요
@Service
public class AuthTokenService {
}
