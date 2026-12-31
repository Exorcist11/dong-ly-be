package com.dongly.modules.article.dto;

import com.dongly.modules.article.entity.Article;
import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Bài viết cho CRM. Trong danh sách thì không có content. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ArticleResponse(
        UUID id,
        String slug,
        String title,
        ArticleCategory category,
        String summary,
        String content,
        UUID coverImageId,
        ArticleStatus status,
        OffsetDateTime publishedAt,
        String updatedBy,
        OffsetDateTime updatedAt,
        Long version
) {
    public static ArticleResponse of(Article a, boolean withContent) {
        return new ArticleResponse(a.getId(), a.getSlug(), a.getTitle(), a.getCategory(), a.getSummary(),
                withContent ? a.getContent() : null, a.getCoverImageId(), a.getStatus(), a.getPublishedAt(),
                a.getUpdatedBy(), a.getUpdatedAt(), a.getVersion());
    }
}
