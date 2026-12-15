package com.back.domain.member.member.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1AdmMemberControllerTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private MemberService memberService;


    @Test
    @DisplayName("다건조회")
    void t1() throws Exception {
        Member actor = memberService.findByUsername("admin").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        List<Member> members = memberService.findAll();

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItems"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(members.size()));

        for (int i = 0; i < members.size(); i++) {
            Member member = members.get(i);

            resultActions
                    .andExpect(jsonPath("$[%d].id".formatted(i)).value(member.getId()))
                    .andExpect(jsonPath("$[%d].createDate".formatted(i)).value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].modifyDate".formatted(i)).value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].username".formatted(i)).value(member.getUsername()))
                    .andExpect(jsonPath("$[%d].name".formatted(i)).value(member.getName()))
                    // 관리자에게도 비밀번호, apiKey는 내보내지 않는다
                    .andExpect(jsonPath("$[%d].password".formatted(i)).doesNotExist())
                    .andExpect(jsonPath("$[%d].apiKey".formatted(i)).doesNotExist());
        }
    }

    @Test
    @DisplayName("단건조회")
    void t2() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members/" + id)
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        Member member = memberService.findById(id).get();

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    @Test
    @DisplayName("다건조회, without permission")
    void t3() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        // 로그인은 했지만(누구인지 앎) 관리자가 아니다 -> 403
        resultActions
                // 시큐리티(hasRole("ADMIN"))가 컨트롤러 전에 막는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("권한이 없습니다."));
    }

    @Test
    @DisplayName("단건조회, without permission")
    void t4() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members/" + id)
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        resultActions
                // 시큐리티(hasRole("ADMIN"))가 컨트롤러 전에 막는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("권한이 없습니다."));
    }

    @Test
    @DisplayName("다건조회, without login")
    void t5() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                )
                .andDo(print());

        // 누구인지조차 모른다 -> 403이 아니라 401
        resultActions
                // 시큐리티(hasRole("ADMIN"))가 컨트롤러 전에 막는다
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."));
    }

    @Test
    @DisplayName("단건조회, with nonexistent id")
    void t6() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        int id = Integer.MAX_VALUE;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members/" + id)
                                .header("Authorization", "Bearer " + actor.getApiKey())
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.resultCode").value("404-1"))
                .andExpect(jsonPath("$.msg").value("해당 데이터가 존재하지 않습니다."));
    }

    @Test
    @DisplayName("다건조회, with admin accessToken")
    void t7() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        String accessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                                // apiKey가 틀려도 accessToken이 진짜면 인증된다 (DB 조회 없이 만든 회원 객체)
                                // -> 그 객체에도 username이 있으므로 관리자인지 판단할 수 있다
                                .header("Authorization", "Bearer wrong-api-key " + accessToken)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItems"))
                .andExpect(status().isOk());
    }
}
