package com.dongly.modules.article.controller;

import com.dongly.common.api.ApiResponse;
import com.dongly.common.api.PageResponse;
import com.dongly.modules.article.dto.ArticleResponse;
import com.dongly.modules.article.dto.SaveArticleRequest;
import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleStatus;
import com.dongly.modules.article.service.ArticleImageService;
import com.dongly.modules.article.service.ArticleService;
import com.dongly.security.CurrentUser;
import com.dongly.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Tag(name = "Articles", description = "Quản lý bài viết trên trang web của khách (Yêu cầu quyền ARTICLE_MANAGE)")
@RestController
@RequestMapping("/api/v1/articles")
@PreAuthorize("hasAuthority('ARTICLE_MANAGE')")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;
    private final ArticleImageService imageService;

    @Operation(summary = "Danh sách bài viết, mới sửa nhất trước")
    @GetMapping
    public ResponseEntity<PageResponse<ArticleResponse>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ArticleCategory category,
            @RequestParam(required = false) ArticleStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(PageResponse.of(articleService.search(keyword, category, status, page, size)));
    }

    @Operation(summary = "Mở một bài viết để sửa")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ArticleResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Lấy bài viết thành công", articleService.get(id)));
    }

    @Operation(summary = "Tạo bài viết, lưu nháp hoặc đăng ngay")
    @PostMapping
    public ResponseEntity<ApiResponse<ArticleResponse>> create(@Valid @RequestBody SaveArticleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Lưu bài viết thành công", articleService.create(request, username())));
    }

    @Operation(summary = "Sửa, đăng hoặc gỡ bài viết. Trả 409 khi người khác vừa sửa")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ArticleResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody SaveArticleRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Lưu bài viết thành công",
                articleService.update(id, request, username())));
    }

    @Operation(summary = "Xóa hẳn bài viết")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        articleService.delete(id, username());
        return ResponseEntity.ok(ApiResponse.success("Xóa bài viết thành công", null));
    }

    @Operation(summary = "Tải ảnh JPG, PNG hoặc WebP lên, trả về mã ảnh")
    @PostMapping(path = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<UUID>> uploadImage(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tải ảnh thành công", imageService.upload(file.getBytes(), username())));
    }

    private static String username() {
        return SecurityUtils.getCurrentUser().map(CurrentUser::username).orElse(null);
    }
}
