package com.walter.lifelog.content.facade

import com.walter.lifelog.content.dto.StaticPageDetailResponse
import com.walter.lifelog.content.dto.StaticPageResponse
import com.walter.lifelog.content.entity.code.StaticPageSourceType
import com.walter.lifelog.content.service.StaticPageService
import com.walter.lifelog.content.util.HtmlMarkupSupporter
import com.walter.lifelog.content.util.HtmlScrapeSupporter
import com.walter.lifelog.shared.annotation.Facade

@Facade
class StaticPageFacade(
    private val staticPageService: StaticPageService,
    private val htmlMarkupSupporter: HtmlMarkupSupporter,
    private val htmlScrapeSupporter: HtmlScrapeSupporter,
) {
    fun registerFromFile(
        requestedPath: String?,
        fileName: String?,
        bytes: ByteArray,
        userSeq: Long,
        overwrite: Boolean,
        isPublic: Boolean,
    ): StaticPageResponse {
        htmlMarkupSupporter.validateFileName(fileName)
        val markup = htmlMarkupSupporter.toValidatedMarkup(bytes)
        return staticPageService.register(
            requestedPath = requestedPath,
            sourceType = StaticPageSourceType.FILE,
            markup = markup,
            title = htmlMarkupSupporter.extractTitle(markup),
            sourceUrl = null,
            sourceFileName = fileName,
            userSeq = userSeq,
            overwrite = overwrite,
            isPublic = isPublic,
        )
    }

    fun registerFromMarkup(
        requestedPath: String?,
        markup: String,
        userSeq: Long,
        overwrite: Boolean,
        isPublic: Boolean,
    ): StaticPageResponse {
        val validated = htmlMarkupSupporter.validateMarkup(markup)
        return staticPageService.register(
            requestedPath = requestedPath,
            sourceType = StaticPageSourceType.PASTE,
            markup = validated,
            title = htmlMarkupSupporter.extractTitle(validated),
            sourceUrl = null,
            sourceFileName = null,
            userSeq = userSeq,
            overwrite = overwrite,
            isPublic = isPublic,
        )
    }

    fun registerFromUrl(
        requestedPath: String?,
        url: String,
        userSeq: Long,
        overwrite: Boolean,
        isPublic: Boolean,
    ): StaticPageResponse {
        val markup = htmlScrapeSupporter.fetchMarkup(url)
        return staticPageService.register(
            requestedPath = requestedPath,
            sourceType = StaticPageSourceType.URL,
            markup = markup,
            title = htmlMarkupSupporter.extractTitle(markup),
            sourceUrl = url.trim(),
            sourceFileName = null,
            userSeq = userSeq,
            overwrite = overwrite,
            isPublic = isPublic,
        )
    }

    fun getPages(): List<StaticPageResponse> = staticPageService.getPages()

    fun getPage(path: String): StaticPageDetailResponse = staticPageService.getPage(path)

    /** 마크업을 바꿔 넣을 때만 등록과 같은 검사를 거치고 제목을 다시 뽑습니다. */
    fun update(path: String, markup: String?, isPublic: Boolean): StaticPageResponse {
        val validated = markup?.let { htmlMarkupSupporter.validateMarkup(it) }
        return staticPageService.update(
            path = path,
            markup = validated,
            title = validated?.let { htmlMarkupSupporter.extractTitle(it) },
            isPublic = isPublic,
        )
    }

    fun delete(path: String) = staticPageService.delete(path)
}
