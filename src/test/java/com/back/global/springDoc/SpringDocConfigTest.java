package com.back.global.springDoc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
public class SpringDocConfigTest {
    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("API 문서에 bearerAuth 인증 방식이 있고, 글 작성 API가 그것을 쓴다")
    void t1() throws Exception {
        // Swagger 화면은 이 JSON 문서를 읽어서 그려진다
        mvc
                .perform(get("/v3/api-docs/apiV1"))
                .andExpect(status().isOk())
                // Authorize 버튼의 정체: Authorization 헤더에 Bearer 값을 넣는 HTTP 인증
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                // 글 작성 요청에 그 인증 방식이 연결되어 있음
                .andExpect(jsonPath("$.paths['/api/v1/posts'].post.security[0].bearerAuth").exists());
    }
}
