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
