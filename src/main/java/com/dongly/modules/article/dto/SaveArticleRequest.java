package com.dongly.modules.article.dto;

import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Nội dung bài viết. Bản nháp chỉ cần tiêu đề, đăng bài thì cần đủ mô tả và nội dung")
public record SaveArticleRequest(
        @NotBlank(message = "Vui lòng nhập tiêu đề")
        @Size(max = 150, message = "Tiêu đề tối đa 150 ký tự")
        String title,

        @NotNull(message = "Vui lòng chọn loại bài viết")
        ArticleCategory category,

        @Size(max = 300, message = "Mô tả ngắn tối đa 300 ký tự")
        String summary,

        @Size(max = 50000, message = "Nội dung tối đa 50.000 ký tự")
        @Schema(description = "Markdown. Ảnh đã tải lên viết là ![mô tả](/article-images/{id})")
        String content,

        UUID coverImageId,

        @NotNull(message = "Thiếu trạng thái bài viết")
        ArticleStatus status,

        @Schema(description = "Phiên bản nhận được khi mở bài, bắt buộc khi sửa")
        Long version
) {}
