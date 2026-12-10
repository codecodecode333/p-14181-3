package com.back.global.springDoc;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "API 서버",
                version = "beta",
                description = "API 서버 문서입니다."
        )
)
// Swagger 문서 오른쪽 위에 "Authorize" 버튼을 만든다.
// 버튼에 apiKey를 넣어 두면, 문서에서 보내는 요청마다 "Authorization: Bearer {입력값}" 헤더가 붙는다.
// - name: 이 인증 방식의 이름. 컨트롤러의 @SecurityRequirement(name = "bearerAuth")와 짝을 이룬다.
// - bearerFormat: 문서에 보여 주는 설명용 꼬리표일 뿐, 동작에는 영향이 없다. (곧 JWT를 도입할 예정)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        bearerFormat = "JWT",
        scheme = "bearer"
)
public class SpringDocConfig {
    @Bean
    public GroupedOpenApi groupApiV1() {
        return GroupedOpenApi.builder()
                .group("apiV1")
                .pathsToMatch("/api/v1/**")
                .build();
    }

    @Bean
    public GroupedOpenApi groupController() {
        return GroupedOpenApi.builder()
                .group("home")
                .pathsToExclude("/api/**")
                .build();
    }
}