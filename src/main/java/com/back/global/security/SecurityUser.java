package com.back.global.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

// 시큐리티에게 넘기는 "인증된 사용자" 정보
// 시큐리티가 기본으로 쓰는 User에는 username, password, authorities(권한)만 있고 id, name 칸이 없다.
// -> User를 물려받아 id, name 칸을 더한다. (나중에 컨트롤러가 회원 정보를 여기서 꺼내 쓸 수 있도록)
@Getter
public class SecurityUser extends User {
    private final int id;
    private final String name;

    public SecurityUser(
            int id,
            String username,
            String name,
            Collection<? extends GrantedAuthority> authorities
    ) {
        // password는 빈 값: 우리는 시큐리티의 아이디·비밀번호 로그인을 쓰지 않으므로 이 칸을 쓸 일이 없다.
        // (비밀번호 확인은 로그인 API가 이미 했고, 그 뒤로는 apiKey·accessToken으로 인증한다)
        super(username, "", authorities);
        this.id = id;
        this.name = name;
    }
}
