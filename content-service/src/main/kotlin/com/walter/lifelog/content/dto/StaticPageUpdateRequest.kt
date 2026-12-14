package com.walter.lifelog.content.dto

import io.swagger.v3.oas.annotations.media.Schema

/**
 * 이미 등록된 정적 웹페이지를 고치는 요청. 경로는 주소에서 받으므로 여기 없습니다.
 *
 * 경로는 바꿀 수 없습니다 — 경로가 곧 공개 주소라 바꾸면 기존 링크가 끊어집니다.
 * 주소를 바꾸려면 새로 등록하고 예전 것을 지우십시오.
 */
@Schema(description = "정적 웹페이지 수정 요청")
data class StaticPageUpdateRequest(
    @Schema(
        description = "바꿀 HTML 마크업 전문. 생략하거나 null 이면 마크업은 그대로 두고 공개 범위만 바꿉니다.",
        example = "<!DOCTYPE html><html><head><title>대시보드</title></head><body>...</body></html>",
    )
    val markup: String? = null,

    // 요청은 Kotlin 모듈이 생성자 파라미터 이름으로 바인딩합니다. @JsonProperty 를
    // 붙이면 Jackson 3 에서 값이 null 로 넘어와 bind 가 깨집니다.
    @Schema(
        description = "링크가 있으면 누구나 볼 수 있게 할지 여부. false 면 로그인한 관리자에게만 보입니다.",
        example = "true",
        defaultValue = "true",
    )
    val isPublic: Boolean = true,
)
