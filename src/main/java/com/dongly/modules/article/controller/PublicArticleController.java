package com.dongly.modules.article.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.common.api.PageResponse;
import com.dongly.modules.article.dto.PublicArticleResponse;
import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleImage;
import com.dongly.modules.article.service.ArticleImageService;
import com.dongly.modules.article.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@Tag(name = "Public Articles", description = "Bài viết đã đăng cho trang web của khách, không cần đăng nhập")
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicArticleController {

    private final ArticleService articleService;
    private final ArticleImageService imageService;

    @Operation(summary = "Các bài đã đăng, mới nhất trước")
    @GetMapping("/articles")
    public ResponseEntity<PageResponse<PublicArticleResponse>> search(
            @RequestParam(required = false) ArticleCategory category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(PageResponse.of(articleService.searchPublished(category, page, size)));
    }

    @Operation(summary = "Nội dung một bài đã đăng")
    @GetMapping("/articles/{slug}")
    public ResponseEntity<ApiResponse<PublicArticleResponse>> get(@PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.success("Lấy bài viết thành công", articleService.getPublished(slug)));
    }

    @Operation(summary = "Ảnh trong bài viết")
    @GetMapping("/article-images/{id}")
    public ResponseEntity<byte[]> image(@PathVariable UUID id) {
        ArticleImage image = imageService.get(id);
        // Ảnh đã tải lên không bao giờ đổi nội dung nên trình duyệt giữ được lâu
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(image.getContent());
    }
}
