package com.back.domain.member.member.entity;

import com.back.global.jpa.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor
public class Member extends BaseEntity {
    @Column(unique = true)
    private String username;
    private String password;
    private String name;
    @Column(unique = true)
    private String apiKey;

    // accessToken 안의 정보만으로 회원 객체를 만든다. (DB 조회 없음)
    // 주의: JPA가 관리하는 객체가 아니므로, 이 객체의 값을 바꿔도 DB에는 저장되지 않는다.
    //       또 토큰에 없는 값(password, apiKey, 가입일 등)은 비어 있다.
    public Member(int id, String username, String name) {
        setId(id);
        this.username = username;
        this.name = name;
    }

    public Member(String username, String password, String name) {
        this.username = username;
        this.password = password;
        this.name = name;
        this.apiKey = UUID.randomUUID().toString();
    }

    // 샘플 데이터처럼 apiKey를 정해진 값으로 바꿔야 할 때만 쓴다. (평소에는 가입 때 만든 UUID 그대로)
    public void modifyApiKey(String apiKey) {
        this.apiKey = apiKey;
    }
}
