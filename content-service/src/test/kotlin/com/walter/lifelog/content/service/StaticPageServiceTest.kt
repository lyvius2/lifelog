package com.walter.lifelog.content.service

import com.walter.lifelog.content.config.exception.StaticPagePathConflictException
import com.walter.lifelog.content.entity.StaticPage
import com.walter.lifelog.content.entity.code.StaticPageSourceType
import com.walter.lifelog.content.repository.StaticPageRepository
import com.walter.lifelog.shared.config.cache.DynamicCacheRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.cache.Cache
import org.springframework.cache.CacheManager
import java.time.LocalDateTime
import org.springframework.dao.DuplicateKeyException

@DisplayName("StaticPageService 테스트")
class StaticPageServiceTest {

    private val staticPageRepository: StaticPageRepository = mockk()
    private val cache: Cache = mockk(relaxed = true)
    private val cacheManager: CacheManager = mockk { every { getCache(any()) } returns cache }
    private val dynamicCacheRegistry: DynamicCacheRegistry = mockk(relaxed = true)
    private val sut = StaticPageService(
        staticPageRepository = staticPageRepository,
        cacheManager = cacheManager,
        dynamicCacheRegistry = dynamicCacheRegistry,
    )

    @Test
    @DisplayName("getContent - 활성 상태의 경로면 마크업과 공개 여부를 함께 돌려준다")
    fun getContent_activePath_returnsMarkupWithVisibility() {
        // given
        val staticPage = createStaticPage(path = "my-page", html = "<html><body>hi</body></html>")
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns staticPage

        // when
        val result = sut.getContent("my-page")

        // then
        assertThat(result?.html).isEqualTo("<html><body>hi</body></html>")
        assertThat(result?.isPublic).isTrue()
    }

    @Test
    @DisplayName("getContent - 비공개로 등록했으면 isPublic 이 false 로 담긴다")
    fun getContent_privatePage_carriesVisibility() {
        // given
        every { staticPageRepository.findByPathAndIsActiveTrue("secret") } returns
            createStaticPage(path = "secret").copy(isPublic = false)

        // when
        val result = sut.getContent("secret")

        // then
        assertThat(result?.isPublic).isFalse()
    }

    @Test
    @DisplayName("getContent - 등록되지 않은 경로면 null 을 돌려준다")
    fun getContent_unknownPath_returnsNull() {
        // given
        every { staticPageRepository.findByPathAndIsActiveTrue("nope") } returns null

        // when
        val result = sut.getContent("nope")

        // then
        assertThat(result).isNull()
    }

    @Test
    @DisplayName("register - 비공개로 등록하면 isPublic 이 false 로 저장된다")
    fun register_private_savesAsNotPublic() {
        // given
        val saved = slot<StaticPage>()
        every { staticPageRepository.existsByPath("secret") } returns false
        every { staticPageRepository.findByPath("secret") } returns null
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        val result = sut.register(
            requestedPath = "secret",
            sourceType = StaticPageSourceType.FILE,
            markup = "<html><body>비밀</body></html>",
            title = null,
            sourceUrl = null,
            sourceFileName = "secret.html",
            userSeq = 1L,
            isPublic = false,
        )

        // then
        assertThat(saved.captured.isPublic).isFalse()
        assertThat(result.isPublic).isFalse()
    }

    @Test
    @DisplayName("register - 덮어쓰면 공개 범위도 새로 지정한 값으로 바뀐다")
    fun register_overwrite_replacesVisibility() {
        // given
        val existing = createStaticPage(path = "my-page").copy(isPublic = true)
        val saved = slot<StaticPage>()
        every { staticPageRepository.findByPath("my-page") } returns existing
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        sut.register(
            requestedPath = "my-page",
            sourceType = StaticPageSourceType.FILE,
            markup = "<html><body>교체</body></html>",
            title = null,
            sourceUrl = null,
            sourceFileName = "new.html",
            userSeq = 1L,
            overwrite = true,
            isPublic = false,
        )

        // then
        assertThat(saved.captured.isPublic).isFalse()
    }

    @Test
    @DisplayName("resolvePath - 규칙에 맞고 쓰이지 않은 경로면 그대로 쓴다")
    fun resolvePath_validAndUnused_returnsAsIs() {
        // given
        every { staticPageRepository.existsByPath("My_Page-1") } returns false

        // when
        val result = sut.resolvePath("My_Page-1")

        // then
        assertThat(result).isEqualTo("My_Page-1")
    }

    @Test
    @DisplayName("resolvePath - 이미 쓰이는 경로면 기존 페이지 정보를 담아 충돌로 거부한다")
    fun resolvePath_duplicated_throwsConflictWithExistingPage() {
        // given
        val existing = createStaticPage(path = "taken")
        every { staticPageRepository.existsByPath("taken") } returns true
        every { staticPageRepository.findByPath("taken") } returns existing

        // when & then
        assertThatThrownBy { sut.resolvePath("taken") }
            .isInstanceOf(StaticPagePathConflictException::class.java)
            .hasMessageContaining("이미 등록된 경로입니다: taken")
        val thrown = runCatching { sut.resolvePath("taken") }.exceptionOrNull()
        assertThat((thrown as StaticPagePathConflictException).existingPage.path).isEqualTo("taken")
        assertThat(thrown.existingPage.url).isEqualTo("/static/taken")
    }

    @Test
    @DisplayName("resolvePath - overwrite 면 이미 쓰이는 경로도 그대로 쓴다")
    fun resolvePath_duplicatedWithOverwrite_returnsAsIs() {
        // given
        every { staticPageRepository.existsByPath("taken") } returns true

        // when
        val result = sut.resolvePath("taken", overwrite = true)

        // then
        assertThat(result).isEqualTo("taken")
        verify(exactly = 0) { staticPageRepository.findByPath(any()) }
    }

    @Test
    @DisplayName("resolvePath - 허용하지 않는 문자가 있으면 거부한다")
    fun resolvePath_invalidCharacters_throws() {
        // given
        val invalidPaths = listOf("한글경로", "with space", "dot.path", "slash/path", "plus+path")

        // when & then
        invalidPaths.forEach { path ->
            assertThatThrownBy { sut.resolvePath(path) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("영문·숫자·하이픈·언더바")
        }
    }

    @Test
    @DisplayName("resolvePath - 20자를 넘으면 거부하고 20자는 허용한다")
    fun resolvePath_lengthBoundary_rejectsOverTwenty() {
        // given
        val exactly20 = "a".repeat(20)
        val over20 = "a".repeat(21)
        every { staticPageRepository.existsByPath(exactly20) } returns false

        // when & then
        assertThat(sut.resolvePath(exactly20)).isEqualTo(exactly20)
        assertThatThrownBy { sut.resolvePath(over20) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    @DisplayName("resolvePath - 경로를 비워 두면 소문자와 숫자 8자로 자동 생성한다")
    fun resolvePath_blank_generatesEightCharPath() {
        // given
        every { staticPageRepository.existsByPath(any()) } returns false

        // when
        val result = sut.resolvePath(null)
        val resultFromBlank = sut.resolvePath("   ")

        // then
        assertThat(result).hasSize(8).matches("^[a-z0-9]{8}$")
        assertThat(resultFromBlank).hasSize(8).matches("^[a-z0-9]{8}$")
    }

    @Test
    @DisplayName("resolvePath - 자동 생성한 경로가 겹치면 다시 뽑는다")
    fun resolvePath_generatedCollision_retries() {
        // given
        every { staticPageRepository.existsByPath(any()) } returnsMany listOf(true, true, false)

        // when
        val result = sut.resolvePath(null)

        // then
        assertThat(result).matches("^[a-z0-9]{8}$")
        verify(exactly = 3) { staticPageRepository.existsByPath(any()) }
    }

    @Test
    @DisplayName("register - 마크업과 경로를 저장하고 해당 키의 캐시를 비운다")
    fun register_savesAndEvictsCache() {
        // given
        val markup = "<html><body>테스트</body></html>"
        val saved = slot<StaticPage>()
        every { staticPageRepository.existsByPath("my-page") } returns false
        every { staticPageRepository.findByPath("my-page") } returns null
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        val result = sut.register(
            requestedPath = "my-page",
            sourceType = StaticPageSourceType.FILE,
            markup = markup,
            title = "테스트 문서",
            sourceUrl = null,
            sourceFileName = "page.html",
            userSeq = 1L,
        )

        // then
        assertThat(result.path).isEqualTo("my-page")
        assertThat(result.url).isEqualTo("/static/my-page")
        assertThat(result.byteSize).isEqualTo(markup.toByteArray(Charsets.UTF_8).size)
        assertThat(saved.captured.html).isEqualTo(markup)
        assertThat(saved.captured.isActive).isTrue()
        verify(exactly = 1) { cache.evict("my-page") }
    }

    @Test
    @DisplayName("delete - 물리 삭제하지 않고 isActive 를 false 로 바꾸고 캐시를 비운다")
    fun delete_softDeletesAndEvictsCache() {
        // given
        val staticPage = createStaticPage(path = "my-page")
        val saved = slot<StaticPage>()
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns staticPage
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        sut.delete("my-page")

        // then
        assertThat(saved.captured.isActive).isFalse()
        verify(exactly = 1) { cache.evict("my-page") }
        verify(exactly = 0) { staticPageRepository.delete(any()) }
    }

    @Test
    @DisplayName("delete - 등록되지 않은 경로면 거부한다")
    fun delete_unknownPath_throws() {
        // given
        every { staticPageRepository.findByPathAndIsActiveTrue("nope") } returns null

        // when & then
        assertThatThrownBy { sut.delete("nope") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("등록되지 않은 경로입니다")
    }

    @Test
    @DisplayName("register - unique index 에서 중복이 걸리면 충돌로 바꿔 돌려준다")
    fun register_duplicateKeyFromIndex_throwsConflict() {
        // given
        every { staticPageRepository.existsByPath("my-page") } returns false
        every { staticPageRepository.findByPath("my-page") } returnsMany listOf(null, createStaticPage("my-page"))
        every { staticPageRepository.save(any()) } throws DuplicateKeyException("E11000 duplicate key")

        // when & then
        assertThatThrownBy { registerFixture(requestedPath = "my-page") }
            .isInstanceOf(StaticPagePathConflictException::class.java)
            .hasMessageContaining("이미 등록된 경로입니다: my-page")
    }

    @Test
    @DisplayName("register - overwrite 면 새 문서를 만들지 않고 기존 문서를 갈아끼운다")
    fun register_overwrite_replacesExistingDocument() {
        // given
        val existing = createStaticPage(path = "my-page").copy(
            id = "507f1f77bcf86cd799439011",
            isActive = false,
            createdAt = LocalDateTime.of(2026, 1, 1, 0, 0),
        )
        val saved = slot<StaticPage>()
        every { staticPageRepository.findByPath("my-page") } returns existing
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        val result = sut.register(
            requestedPath = "my-page",
            sourceType = StaticPageSourceType.URL,
            markup = "<html><body>새 본문입니다</body></html>",
            title = "새 제목",
            sourceUrl = "https://example.com",
            sourceFileName = null,
            userSeq = 2L,
            overwrite = true,
        )

        // then
        assertThat(saved.captured.id).isEqualTo("507f1f77bcf86cd799439011")
        assertThat(saved.captured.createdAt).isEqualTo(LocalDateTime.of(2026, 1, 1, 0, 0))
        assertThat(saved.captured.updatedAt).isNotNull()
        assertThat(saved.captured.html).isEqualTo("<html><body>새 본문입니다</body></html>")
        assertThat(saved.captured.title).isEqualTo("새 제목")
        assertThat(saved.captured.sourceType).isEqualTo(StaticPageSourceType.URL)
        assertThat(saved.captured.isActive).isTrue()
        assertThat(result.url).isEqualTo("/static/my-page")
        verify(exactly = 1) { cache.evict("my-page") }
        verify(exactly = 0) { staticPageRepository.existsByPath(any()) }
    }

    private fun registerFixture(requestedPath: String?, overwrite: Boolean = false) = sut.register(
        requestedPath = requestedPath,
        sourceType = StaticPageSourceType.FILE,
        markup = "<html><body>테스트 본문입니다</body></html>",
        title = null,
        sourceUrl = null,
        sourceFileName = "page.html",
        userSeq = 1L,
        overwrite = overwrite,
    )

    @Test
    @DisplayName("getPage - 활성 상태의 경로면 마크업 전문까지 담아 돌려준다")
    fun getPage_activePath_includesMarkup() {
        // given
        val html = "<html><body>상세</body></html>"
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns
            createStaticPage(path = "my-page", html = html)

        // when
        val result = sut.getPage("my-page")

        // then
        assertThat(result.markup).isEqualTo(html)
        assertThat(result.path).isEqualTo("my-page")
        assertThat(result.url).isEqualTo("/static/my-page")
    }

    @Test
    @DisplayName("getPage - 등록되지 않은 경로면 거부한다")
    fun getPage_unknownPath_throws() {
        // given
        every { staticPageRepository.findByPathAndIsActiveTrue("missing") } returns null

        // when & then
        assertThatThrownBy { sut.getPage("missing") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("등록되지 않은 경로")
    }

    @Test
    @DisplayName("update - 마크업을 넣으면 본문·크기·제목·수정시각을 함께 갈아끼운다")
    fun update_withMarkup_replacesBodyAndTitle() {
        // given
        val existing = createStaticPage(path = "my-page")
        val newMarkup = "<html><body>바뀐 내용</body></html>"
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns existing
        val saved = slot<StaticPage>()
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        val result = sut.update("my-page", newMarkup, "새 제목", isPublic = false)

        // then
        assertThat(saved.captured.html).isEqualTo(newMarkup)
        assertThat(saved.captured.byteSize).isEqualTo(newMarkup.toByteArray(Charsets.UTF_8).size)
        assertThat(saved.captured.title).isEqualTo("새 제목")
        assertThat(saved.captured.isPublic).isFalse()
        assertThat(saved.captured.updatedAt).isNotNull()
        assertThat(result.path).isEqualTo("my-page")
        verify(exactly = 1) { cache.evict("my-page") }
    }

    @Test
    @DisplayName("update - 마크업이 null 이면 본문과 제목은 그대로 두고 공개 범위만 바꾼다")
    fun update_withoutMarkup_keepsBodyAndTitle() {
        // given
        val existing = createStaticPage(path = "my-page")
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns existing
        val saved = slot<StaticPage>()
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        sut.update("my-page", markup = null, title = null, isPublic = false)

        // then
        assertThat(saved.captured.html).isEqualTo(existing.html)
        assertThat(saved.captured.byteSize).isEqualTo(existing.byteSize)
        assertThat(saved.captured.title).isEqualTo(existing.title)
        assertThat(saved.captured.isPublic).isFalse()
    }

    @Test
    @DisplayName("update - 경로와 등록 방식은 건드리지 않는다")
    fun update_keepsPathAndSourceType() {
        // given
        val existing = createStaticPage(path = "my-page")
        every { staticPageRepository.findByPathAndIsActiveTrue("my-page") } returns existing
        val saved = slot<StaticPage>()
        every { staticPageRepository.save(capture(saved)) } answers { saved.captured }

        // when
        sut.update("my-page", "<html><body>새 내용</body></html>", "제목", isPublic = true)

        // then
        assertThat(saved.captured.path).isEqualTo(existing.path)
        assertThat(saved.captured.sourceType).isEqualTo(existing.sourceType)
        assertThat(saved.captured.sourceFileName).isEqualTo(existing.sourceFileName)
        assertThat(saved.captured.createdAt).isEqualTo(existing.createdAt)
    }

    @Test
    @DisplayName("update - 등록되지 않은 경로면 거부하고 저장하지 않는다")
    fun update_unknownPath_throwsAndDoesNotSave() {
        // given
        every { staticPageRepository.findByPathAndIsActiveTrue("missing") } returns null

        // when & then
        assertThatThrownBy { sut.update("missing", "<html><body>x</body></html>", "제목", true) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("등록되지 않은 경로")
        verify(exactly = 0) { staticPageRepository.save(any()) }
    }

    private fun createStaticPage(
        path: String = "my-page",
        html: String = "<html><body>content</body></html>",
    ) = StaticPage(
        id = "507f1f77bcf86cd799439011",
        path = path,
        sourceType = StaticPageSourceType.FILE,
        sourceFileName = "page.html",
        title = "제목",
        html = html,
        byteSize = html.toByteArray(Charsets.UTF_8).size,
        userSeq = 1L,
    )
}
