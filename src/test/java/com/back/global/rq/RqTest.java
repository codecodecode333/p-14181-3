package com.back.global.rq;

import com.back.global.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@SpringBootTest
public class RqTest {
    @Autowired
    private Rq rq;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("인증 필터가 회원을 맡겨 두지 않았으면 getActor는 null 대신 401-1")
    void t1() {
        // 인증 정보 없이 들어온 요청 (필터가 setActor를 부르지 않은 상태)
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest(), new MockHttpServletResponse())
        );

        assertThatThrownBy(() -> rq.getActor())
                .isInstanceOf(ServiceException.class)
                .hasMessage("401-1 : 로그인 후 이용해주세요.");
    }
}
