package com.back.global.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class SecurityConfigTest {
    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("시큐리티가 막지 않고, 같은 사이트의 frame만 허용한다")
    void t1() throws Exception {
        mvc
                .perform(
                        get("/api/v1/posts")
                )
                .andDo(print())
                // 로그인 없이 볼 수 있는 API가 시큐리티 기본 동작(401, Basic 로그인 요구)에 막히지 않는다
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                // H2 콘솔(frame 사용)을 위해 DENY가 아니라 SAMEORIGIN
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
    }

    @Test
    @DisplayName("로그인 없이 글·댓글 조회는 된다")
    void t2() throws Exception {
        mvc.perform(get("/api/v1/posts/1")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/posts/1/comments")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/posts/1/comments/1")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("로그인 없이 댓글 작성 -> 컨트롤러 전에 401-1")
    void t3() throws Exception {
        mvc
                .perform(
                        post("/api/v1/posts/1/comments")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print())
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."));
    }

    @Test
    @DisplayName("로그인 없이 글 삭제 -> 컨트롤러 전에 401-1")
    void t4() throws Exception {
        mvc
                .perform(delete("/api/v1/posts/1"))
                .andDo(print())
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"));
    }

    @Test
    @DisplayName("글 번호 자리에 숫자가 아니면 허용 규칙에 안 맞아서 로그인이 필요하다")
    void t5() throws Exception {
        // "/api/*/posts/{id:\\d+}"는 숫자만 맞는다 -> abc는 아래쪽 authenticated() 규칙으로 간다
        mvc
                .perform(get("/api/v1/posts/abc"))
                .andDo(print())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"));
    }
}
