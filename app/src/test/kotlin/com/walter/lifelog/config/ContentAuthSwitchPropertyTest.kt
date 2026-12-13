package com.walter.lifelog.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.Banner
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource

/**
 * `content.require-auth` 는 이름에 하이픈이 섞여 있어 환경변수 이름이
 * 자명하지 않습니다. 이 스위치가 조용히 먹지 않으면 정적 웹페이지가 그대로 열리므로
 * 문서에 적어 둔 이름이 실제로 닿는지 확인합니다.
 */
@DisplayName("정적 컨텐츠 인증 스위치 속성 테스트")
class ContentAuthSwitchPropertyTest {

    @Configuration(proxyBeanMethods = false)
    private class EmptyConfig

    @Test
    @DisplayName("아무것도 지정하지 않으면 인증 없이 볼 수 있다")
    fun default_doesNotRequireAuth() {
        // given & when
        run(StandardEnvironment()).use { context ->
            // then
            assertThat(context.environment.getProperty(REQUIRE_AUTH, Boolean::class.javaObjectType)).isFalse()
        }
    }

    @Test
    @DisplayName("CONTENT_REQUIRE_AUTH 환경변수로 켤 수 있다")
    fun environmentVariable_enablesRequireAuth() {
        // given
        val environment = environmentWith("CONTENT_REQUIRE_AUTH" to "true")

        // when
        run(environment).use { context ->
            // then
            assertThat(context.environment.getProperty(REQUIRE_AUTH, Boolean::class.javaObjectType)).isTrue()
        }
    }

    private fun run(environment: StandardEnvironment) =
        SpringApplicationBuilder(EmptyConfig::class.java)
            .web(WebApplicationType.NONE)
            .bannerMode(Banner.Mode.OFF)
            .environment(environment)
            .run()

    private fun environmentWith(vararg variables: Pair<String, String>): StandardEnvironment {
        val environment = StandardEnvironment()
        environment.propertySources.replace(
            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
            SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                System.getenv() + variables.toMap(),
            ),
        )
        return environment
    }

    companion object {
        private const val REQUIRE_AUTH = "content.require-auth"
    }
}
