package com.walter.lifelog.content.dto

import com.fasterxml.jackson.annotation.JsonProperty
import com.walter.lifelog.content.entity.StaticPage
import com.walter.lifelog.content.entity.code.StaticPageSourceType
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

/**
 * 관리 화면이 한 건을 편집할 때 쓰는 응답. 목록 응답과 달리 마크업 전문을 포함합니다.
 *
 * 마크업은 수 MB 까지 커질 수 있어 목록에는 싣지 않고 여기서만 내려줍니다.
 */
@Schema(description = "정적 웹페이지 상세 (마크업 포함)")
data class StaticPageDetailResponse(
    @Schema(description = "접속 경로", example = "a7f3k9d2")
    val path: String,

    @Schema(description = "전체 접속 주소", example = "/static/a7f3k9d2")
    val url: String,

    @Schema(description = "등록 방식", example = "PASTE")
    val sourceType: StaticPageSourceType,

    @Schema(description = "스크랩 원본 주소")
    val sourceUrl: String? = null,

    @Schema(description = "업로드한 파일명")
    val sourceFileName: String? = null,

    @Schema(description = "문서 title", example = "Sales Dashboard")
    val title: String? = null,

    @Schema(description = "마크업 바이트 크기", example = "48213")
    val byteSize: Int,

    @get:JsonProperty("isPublic")
    @Schema(description = "링크가 있으면 누구나 볼 수 있는지 여부", example = "true")
    val isPublic: Boolean = true,

    @Schema(description = "등록 시각")
    val createdAt: LocalDateTime? = null,

    @Schema(description = "마지막 수정 시각")
    val updatedAt: LocalDateTime? = null,

    @Schema(description = "HTML 마크업 전문")
    val markup: String,
) {
    companion object {
        fun of(staticPage: StaticPage) = StaticPageDetailResponse(
            path = staticPage.path,
            url = "${StaticPageResponse.URL_PREFIX}${staticPage.path}",
            sourceType = staticPage.sourceType,
            sourceUrl = staticPage.sourceUrl,
            sourceFileName = staticPage.sourceFileName,
            title = staticPage.title,
            byteSize = staticPage.byteSize,
            isPublic = staticPage.isPublic,
            createdAt = staticPage.createdAt,
            updatedAt = staticPage.updatedAt,
            markup = staticPage.html,
        )
    }
}
