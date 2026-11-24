package com.walter.lifelog.config

import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.MapPropertySource
import java.net.URI

/**
 * 관측(로그·trace) 전송 설정을 환경에서 미리 정리한다.
 *
 * `LOKI_URL` 에서 호스트를 뽑아 [HOST_PROPERTY] 로 노출한다. trace 엔드포인트의 기본
 * 호스트가 이 값을 참조하므로 관측 스택 주소를 한 번만 지정하면 된다.
 *
 * [LOKI_ENABLED_PROPERTY] 는 root logger 가 참조할 appender 이름으로 바꿔
 * [LOKI_APPENDER_REF_PROPERTY] 로 노출한다. logback 의 조건부 설정(`<if>`)은 Janino 를
 * 요구하고, Janino 는 런타임 바이트코드 생성에 의존해 네이티브 이미지에서 쓸 수 없다.
 * 그래서 조건문 대신 참조할 appender 이름을 골라준다.
 *
 * `addLast` 로 가장 낮은 우선순위에 추가하므로 같은 이름을 직접 주면 그 값이 이긴다.
 */
class ObservabilityHostEnvironmentPostProcessor : EnvironmentPostProcessor {

    companion object {
        const val HOST_PROPERTY = "lifelog.observability.host"
        const val LOKI_URL_PROPERTY = "LOKI_URL"
        const val LOKI_ENABLED_PROPERTY = "lifelog.observability.loki.enabled"
        const val LOKI_APPENDER_REF_PROPERTY = "lifelog.observability.loki.appender-ref"
        const val DEFAULT_HOST = "localhost"
        const val LOKI_APPENDER = "LOKI"
        const val NOP_APPENDER = "NOP"

        private const val SOURCE_NAME = "lifelogObservabilityHost"
    }

    override fun postProcessEnvironment(
        environment: ConfigurableEnvironment,
        application: SpringApplication,
    ) {
        if (environment.propertySources.contains(SOURCE_NAME)) {
            return
        }
        environment.propertySources.addLast(
            MapPropertySource(
                SOURCE_NAME,
                mapOf(
                    HOST_PROPERTY to hostOf(environment.getProperty(LOKI_URL_PROPERTY)),
                    LOKI_APPENDER_REF_PROPERTY to appenderRefOf(environment),
                ),
            ),
        )
    }

    /**
     * 전송이 꺼져 있으면 root logger 가 Loki 대신 아무것도 하지 않는 appender 를 본다.
     * 읽을 수 없는 값이 기동을 막으면 안 되므로 그때도 꺼진 쪽으로 둔다.
     */
    private fun appenderRefOf(environment: ConfigurableEnvironment): String {
        val enabled = runCatching {
            environment.getProperty(LOKI_ENABLED_PROPERTY, Boolean::class.javaObjectType, false)
        }.getOrDefault(false)
        return if (enabled) LOKI_APPENDER else NOP_APPENDER
    }

    /** 잘못된 주소 때문에 기동이 실패하면 안 되므로 읽히지 않으면 기본값으로 돌아간다. */
    private fun hostOf(lokiUrl: String?): String {
        if (lokiUrl.isNullOrBlank()) {
            return DEFAULT_HOST
        }
        return runCatching { URI(lokiUrl.trim()).host }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_HOST
    }
}
