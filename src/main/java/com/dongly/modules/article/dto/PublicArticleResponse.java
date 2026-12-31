package com.dongly.modules.article.dto;

import com.dongly.modules.article.entity.Article;
import com.dongly.modules.article.entity.ArticleCategory;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Bài đã đăng cho trang web của khách: không có tên tài khoản nhân viên. Trong danh sách thì không có content. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicArticleResponse(
        String slug,
        String title,
        ArticleCategory category,
        String summary,
        String content,
        UUID coverImageId,
        OffsetDateTime publishedAt,
        OffsetDateTime updatedAt
) {
    public static PublicArticleResponse of(Article a, boolean withContent) {
        return new PublicArticleResponse(a.getSlug(), a.getTitle(), a.getCategory(), a.getSummary(),
                withContent ? a.getContent() : null, a.getCoverImageId(), a.getPublishedAt(), a.getUpdatedAt());
    }
}
