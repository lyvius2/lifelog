package com.walter.lifelog.web.controller;

import com.walter.lifelog.content.dto.StaticPageContent;
import com.walter.lifelog.content.service.StaticPageService;
import com.walter.lifelog.shared.util.AdminAccessResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.nio.charset.StandardCharsets;

/**
 * 등록된 정적 웹페이지를 /static/{path} 로 내려줍니다.
 *
 * 주 용도는 claude.ai 에서 만든 단일 파일 아티팩트입니다. 마크업을 그대로 내보내야
 * 아티팩트가 claude.ai 에서와 같이 동작하므로, 감싸지 않고 본문으로 씁니다.
 *
 * 다만 이렇게 하면 업로드한 스크립트가 이 사이트와 같은 origin 에서 돌게 됩니다.
 * CSP 로 외부 전송과 form 전송을 막고, 스크립트 출처는 아티팩트가 실제로 쓰는
 * CDN 으로만 한정합니다. connect-src 에 'self' 를 넣지 않는 것이 핵심입니다 —
 * 넣으면 업로드한 스크립트가 관리자 세션으로 이 사이트의 API 를 부를 수 있습니다.
 *
 * Google Maps 는 스크립트를 받은 뒤 타일과 로깅을 googleapis 로 직접 호출하므로
 * script-src 와 connect-src 양쪽에 Google 호스트가 있어야 합니다. 'self' 는 여전히
 * 넣지 않으므로 올린 스크립트가 이 사이트의 API 를 부를 수 없는 것은 그대로입니다.
 *
 * 비공개로 등록한 페이지는 로그인한 관리자에게만 보입니다. 권한이 없을 때 403 을
 * 주면 그 경로에 무언가 있다는 사실이 드러나므로, 없는 경로와 똑같이 404 를 줍니다.
 *
 * <p>{@code content.require-auth} 가 켜져 있으면 공개로 등록한 페이지까지
 * 로그인해야 볼 수 있습니다. 이때는 저장소를 보기 전에 로그인 화면을 내려주므로
 * 경로가 있는지 없는지조차 드러나지 않습니다.
 */
@Controller
public class StaticPageViewController {

    /** 로그인하지 않은 접근에 내려주는 화면. 로그인 모달을 띄웁니다. */
    private static final String AUTH_REQUIRED_VIEW = "static-page-auth";

    private static final String CONTENT_SECURITY_POLICY = String.join(" ",
            "default-src 'self' data: blob:;",
            "script-src 'unsafe-inline' 'unsafe-eval' https://cdnjs.cloudflare.com",
            "https://cdn.jsdelivr.net https://unpkg.com https://cdn.tailwindcss.com",
            "https://code.jquery.com https://maps.googleapis.com https://maps.gstatic.com;",
            "style-src 'unsafe-inline' https://fonts.googleapis.com https://cdnjs.cloudflare.com",
            "https://cdn.jsdelivr.net https://unpkg.com;",
            "font-src data: https://fonts.gstatic.com https://cdnjs.cloudflare.com https://cdn.jsdelivr.net;",
            "img-src 'self' data: blob: https:;",
            "media-src 'self' data: blob: https:;",
            "connect-src https://cdnjs.cloudflare.com https://cdn.jsdelivr.net https://unpkg.com",
            "https://*.googleapis.com https://*.gstatic.com data: blob:;",
            "frame-ancestors 'self';",
            "base-uri 'none';",
            "form-action 'none';",
            "object-src 'none'");

    private final StaticPageService staticPageService;
    private final String jwtSecretKey;
    private final boolean requireAuth;

    public StaticPageViewController(StaticPageService staticPageService,
                                    @Value("${jwt.secret-key:tempKey}") String jwtSecretKey,
                                    @Value("${content.require-auth:false}") boolean requireAuth) {
        this.staticPageService = staticPageService;
        this.jwtSecretKey = jwtSecretKey;
        this.requireAuth = requireAuth;
    }

    /*
      마크업은 ResponseEntity 로, 로그인 화면은 ModelAndView 로 내려주므로 반환형이
      하나로 좁혀지지 않습니다. CustomErrorController 도 같은 이유로 Object 입니다.
    */
    @GetMapping("/static/{path}")
    public Object serve(@PathVariable("path") String path,
                        HttpServletRequest request) throws NoResourceFoundException {
        final boolean admin = isAdmin(request);
        if (requireAuth && !admin) {
            return new ModelAndView(AUTH_REQUIRED_VIEW, HttpStatus.UNAUTHORIZED);
        }

        final StaticPageContent content = staticPageService.getContent(path);
        if (content == null || (!content.isPublic() && !admin)) {
            throw new NoResourceFoundException(HttpMethod.GET, path, "/static/" + path);
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noCache())
                .header("Content-Security-Policy", CONTENT_SECURITY_POLICY)
                .header("Referrer-Policy", "no-referrer")
                .body(content.getHtml());
    }

    private boolean isAdmin(HttpServletRequest request) {
        final HttpSession session = request.getSession(false);
        final Object sessionUserSeq = session == null ? null : session.getAttribute("userSeq");
        return AdminAccessResolver
                .resolveUserSeq(request.getHeader("Authorization"), sessionUserSeq, jwtSecretKey)
                .isPresent();
    }
}
