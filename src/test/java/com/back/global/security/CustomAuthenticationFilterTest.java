package com.back.global.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class) // 테스트 중 콘솔에 찍힌 로그를 읽을 수 있게 해 준다
public class CustomAuthenticationFilterTest {
    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("요청마다 커스텀 인증 필터를 딱 한 번 지나간다")
    void t1(CapturedOutput output) throws Exception {
        mvc
                .perform(get("/api/v1/posts"))
                .andExpect(status().isOk());

        // 필터는 시큐리티 필터 묶음 안과 서블릿 필터, 두 곳에 등록되지만 OncePerRequestFilter라서 한 번만 실행된다
        // (DEBUG 로그는 test 프로필에서 켜 두었다)
        String log = "Processing request for /api/v1/posts";
        assertThat(output.getOut().split(log, -1).length - 1).isEqualTo(1);
    }
}
