package com.back.global.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
}
