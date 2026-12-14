package com.walter.lifelog.content.facade

import com.walter.lifelog.content.dto.StaticPageResponse
import com.walter.lifelog.content.entity.code.StaticPageSourceType
import com.walter.lifelog.content.service.StaticPageService
import com.walter.lifelog.content.util.HtmlMarkupSupporter
import com.walter.lifelog.content.util.HtmlScrapeSupporter
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("StaticPageFacade 테스트")
class StaticPageFacadeTest {

    private val staticPageService: StaticPageService = mockk()
    private val htmlScrapeSupporter: HtmlScrapeSupporter = mockk()
    private val sut = StaticPageFacade(staticPageService, HtmlMarkupSupporter(), htmlScrapeSupporter)

    @Test
    @DisplayName("registerFromMarkup - 붙여넣은 마크업을 PASTE 출처로 등록하고 title 을 뽑는다")
    fun registerFromMarkup_validMarkup_registersAsPaste() {
        // given
        val markup = createMarkup()
        every {
            staticPageService.register(any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns createResponse()

        // when
        val response = sut.registerFromMarkup("my-page", markup, 1L, overwrite = false, isPublic = true)

        // then
        assertThat(response.sourceType).isEqualTo(StaticPageSourceType.PASTE)
        verify(exactly = 1) {
            staticPageService.register(
                requestedPath = "my-page",
                sourceType = StaticPageSourceType.PASTE,
                markup = markup,
                title = "대시보드",
                sourceUrl = null,
                sourceFileName = null,
                userSeq = 1L,
                overwrite = false,
                isPublic = true,
            )
        }
    }

    @Test
    @DisplayName("registerFromMarkup - HTML 문서가 아니면 등록하지 않고 거부한다")
    fun registerFromMarkup_notHtml_throws() {
        // given
        val markup = "그냥 한참 길게 적어둔 평범한 텍스트입니다. 태그가 하나도 없습니다."

        // when & then
        assertThatThrownBy { sut.registerFromMarkup(null, markup, 1L, false, true) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("HTML 문서로 보이지 않습니다")
        verify(exactly = 0) {
            staticPageService.register(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    @DisplayName("update - 마크업을 넣으면 등록과 같은 검사를 거치고 제목을 다시 뽑아 넘긴다")
    fun update_withMarkup_validatesAndExtractsTitle() {
        // given
        val markup = createMarkup()
        every { staticPageService.update(any(), any(), any(), any()) } returns createResponse()

        // when
        sut.update("my-page", markup, isPublic = false)

        // then
        verify(exactly = 1) {
            staticPageService.update(
                path = "my-page",
                markup = markup,
                title = "대시보드",
                isPublic = false,
            )
        }
    }

    @Test
    @DisplayName("update - 마크업이 null 이면 검사 없이 공개 범위만 넘긴다")
    fun update_withoutMarkup_passesNullThrough() {
        // given
        every { staticPageService.update(any(), any(), any(), any()) } returns createResponse()

        // when
        sut.update("my-page", markup = null, isPublic = true)

        // then
        verify(exactly = 1) {
            staticPageService.update(path = "my-page", markup = null, title = null, isPublic = true)
        }
    }

    @Test
    @DisplayName("update - HTML 문서로 보이지 않는 마크업은 저장까지 가지 않는다")
    fun update_invalidMarkup_rejectedBeforeService() {
        // when & then
        assertThatThrownBy { sut.update("my-page", "그냥 글입니다", isPublic = true) }
            .isInstanceOf(IllegalArgumentException::class.java)
        verify(exactly = 0) { staticPageService.update(any(), any(), any(), any()) }
    }

    private fun createMarkup(): String =
        "<!DOCTYPE html><html><head><title>대시보드</title></head><body><p>본문</p></body></html>"

    private fun createResponse(): StaticPageResponse = StaticPageResponse(
        path = "my-page",
        url = "/static/my-page",
        sourceType = StaticPageSourceType.PASTE,
        byteSize = 100,
    )
}
