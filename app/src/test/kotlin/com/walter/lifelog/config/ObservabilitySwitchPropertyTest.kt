package com.walter.lifelog.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.boot.Banner
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource

/**
 * 스위치는 `application.yml` 에 선언하고 [ObservabilityHostEnvironmentPostProcessor] 가
 * 읽습니다. 후처리기가 설정 파일보다 먼저 돌면 환경변수만 먹고 property 는 조용히
 * 무시되므로, 순서가 맞는지를 실제로 기동해 확인합니다.
 *
 * 자동 구성 없는 빈 설정으로 띄우므로 DB·캐시에 붙지 않습니다.
 */
@DisplayName("관측 전송 스위치 속성 테스트")
class ObservabilitySwitchPropertyTest {

    @Configuration(proxyBeanMethods = false)
    private class EmptyConfig

    @Test
    @DisplayName("아무것도 지정하지 않으면 로그·trace 전송이 모두 꺼져 있다")
    fun defaults_bothDisabled() {
        // given & when
        run().use { context ->
            val environment = context.environment

            // then
            assertThat(booleanOf(environment, LOKI_ENABLED)).isFalse()
            assertThat(booleanOf(environment, TRACING_ENABLED)).isFalse()
            assertThat(booleanOf(environment, TRACING_EXPORT_ENABLED)).isFalse()
            assertThat(appenderRef(environment))
                .isEqualTo(ObservabilityHostEnvironmentPostProcessor.NOP_APPENDER)
        }
    }

    @Test
    @DisplayName("Loki 스위치를 켜면 root logger 가 참조할 appender 가 LOKI 로 바뀐다")
    fun lokiEnabled_appenderRefBecomesLoki() {
        // given & when
        run("--$LOKI_ENABLED=true").use { context ->
            // then
            assertThat(appenderRef(context.environment))
                .isEqualTo(ObservabilityHostEnvironmentPostProcessor.LOKI_APPENDER)
        }
    }

    @Test
    @DisplayName("trace 스위치를 켜면 Spring Boot 의 전송 속성까지 함께 켜진다")
    fun tracingEnabled_exportPropertyBecomesTrue() {
        // given & when
        run("--$TRACING_ENABLED=true").use { context ->
            // then
            assertThat(booleanOf(context.environment, TRACING_EXPORT_ENABLED)).isTrue()
        }
    }

    /** 문서에 적어 둔 환경변수 이름이 실제로 같은 속성에 닿는지 확인합니다. */
    @Test
    @DisplayName("문서의 환경변수 이름으로도 스위치가 켜진다")
    fun environmentVariableNames_enableBothSwitches() {
        // given
        val environment = environmentWith(
            "LIFELOG_OBSERVABILITY_LOKI_ENABLED" to "true",
            "LIFELOG_OBSERVABILITY_TRACING_ENABLED" to "true",
        )

        // when
        SpringApplicationBuilder(EmptyConfig::class.java)
            .web(WebApplicationType.NONE)
            .bannerMode(Banner.Mode.OFF)
            .environment(environment)
            .run()
            .use { context ->
                // then
                assertThat(appenderRef(context.environment))
                    .isEqualTo(ObservabilityHostEnvironmentPostProcessor.LOKI_APPENDER)
                assertThat(booleanOf(context.environment, TRACING_EXPORT_ENABLED)).isTrue()
            }
    }

    private fun run(vararg args: String): ConfigurableApplicationContext =
        SpringApplicationBuilder(EmptyConfig::class.java)
            .web(WebApplicationType.NONE)
            .bannerMode(Banner.Mode.OFF)
            .run(*args)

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

    private fun appenderRef(environment: Environment): String? =
        environment.getProperty(ObservabilityHostEnvironmentPostProcessor.LOKI_APPENDER_REF_PROPERTY)

    private fun booleanOf(environment: Environment, name: String): Boolean? =
        environment.getProperty(name, Boolean::class.javaObjectType)

    companion object {
        private const val LOKI_ENABLED = "lifelog.observability.loki.enabled"
        private const val TRACING_ENABLED = "lifelog.observability.tracing.enabled"
        private const val TRACING_EXPORT_ENABLED = "management.tracing.export.enabled"
    }
}
