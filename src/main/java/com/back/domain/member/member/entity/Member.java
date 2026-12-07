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
}
