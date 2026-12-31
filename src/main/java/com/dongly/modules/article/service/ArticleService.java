package com.dongly.modules.article.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.article.dto.ArticleResponse;
import com.dongly.modules.article.dto.PublicArticleResponse;
import com.dongly.modules.article.dto.SaveArticleRequest;
import com.dongly.modules.article.entity.Article;
import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleStatus;
import com.dongly.modules.article.repository.ArticleImageRepository;
import com.dongly.modules.article.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

/** Soạn, đăng và đọc bài viết. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ArticleRepository articleRepository;
    private final ArticleImageRepository imageRepository;

    @Transactional(readOnly = true)
    public Page<ArticleResponse> search(String keyword, ArticleCategory category, ArticleStatus status, int page, int size) {
        return articleRepository.findAll(matching(keyword, category, status),
                        pageOf(page, size, Sort.by(Sort.Direction.DESC, "updatedAt")))
                .map(article -> ArticleResponse.of(article, false));
    }

    @Transactional(readOnly = true)
    public ArticleResponse get(UUID id) {
        return ArticleResponse.of(articleRepository.findById(id).orElseThrow(ArticleService::notFound), true);
    }

    @Transactional
    public ArticleResponse create(SaveArticleRequest request, String username) {
        Article article = new Article();
        article.setCreatedBy(username);
        return save(article, request, username);
    }

    @Transactional
    public ArticleResponse update(UUID id, SaveArticleRequest request, String username) {
        Article article = articleRepository.findByIdForUpdate(id).orElseThrow(ArticleService::notFound);
        if (!article.getVersion().equals(request.version())) {
            throw new AppException(ErrorCode.RESOURCE_ALREADY_EXISTS,
                    "Bài viết vừa được người khác sửa. Hãy chép lại phần bạn viết rồi mở lại bài");
        }
        return save(article, request, username);
    }

    @Transactional
    public void delete(UUID id, String username) {
        Article article = articleRepository.findByIdForUpdate(id).orElseThrow(ArticleService::notFound);
        articleRepository.delete(article);
        log.info("{} xóa bài viết {}", username, article.getSlug());
    }

    @Transactional(readOnly = true)
    public Page<PublicArticleResponse> searchPublished(ArticleCategory category, int page, int size) {
        return articleRepository.findAll(matching(null, category, ArticleStatus.PUBLISHED),
                        pageOf(page, size, Sort.by(Sort.Direction.DESC, "publishedAt")))
                .map(article -> PublicArticleResponse.of(article, false));
    }

    @Transactional(readOnly = true)
    public PublicArticleResponse getPublished(String slug) {
        return PublicArticleResponse.of(articleRepository.findBySlugAndStatus(slug, ArticleStatus.PUBLISHED)
                .orElseThrow(ArticleService::notFound), true);
    }

    private ArticleResponse save(Article article, SaveArticleRequest request, String username) {
        String summary = request.summary() == null ? "" : request.summary().trim();
        String content = request.content() == null ? "" : request.content().trim();
        boolean publishing = request.status() == ArticleStatus.PUBLISHED;
        if (publishing && (summary.isEmpty() || content.isEmpty())) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Cần có mô tả ngắn và nội dung trước khi đăng bài");
        }
        if (request.coverImageId() != null && !imageRepository.existsById(request.coverImageId())) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Không tìm thấy ảnh bìa");
        }

        String title = request.title().trim();
        // Bài đã từng đăng thì giữ đường dẫn cũ để link khách đã lưu hoặc Google đã ghi nhận không bị hỏng
        if (article.getPublishedAt() == null && !title.equals(article.getTitle())) {
            article.setSlug(freeSlug(ArticleSlug.of(title), article.getSlug()));
        }
        article.setTitle(title);
        article.setCategory(request.category());
        article.setSummary(summary);
        article.setContent(content);
        article.setCoverImageId(request.coverImageId());
        if (publishing && article.getPublishedAt() == null) {
            article.setPublishedAt(OffsetDateTime.now());
        }
        if (request.status() != article.getStatus()) {
            log.info("{} chuyển bài viết {} sang {}", username, article.getSlug(), request.status());
        }
        article.setStatus(request.status());
        article.setUpdatedBy(username);
        return ArticleResponse.of(articleRepository.saveAndFlush(article), true);
    }

    private String freeSlug(String base, String current) {
        String slug = base;
        for (int i = 2; !slug.equals(current) && articleRepository.existsBySlug(slug); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }

    private static Specification<Article> matching(String keyword, ArticleCategory category, ArticleStatus status) {
        return (root, query, cb) -> {
            var condition = cb.conjunction();
            if (keyword != null && !keyword.isBlank()) {
                String text = keyword.trim().toLowerCase(Locale.ROOT).replaceAll("([\\\\%_])", "\\\\$1");
                condition = cb.and(condition, cb.like(cb.lower(root.get("title")), "%" + text + "%", '\\'));
            }
            if (category != null) {
                condition = cb.and(condition, cb.equal(root.get("category"), category));
            }
            if (status != null) {
                condition = cb.and(condition, cb.equal(root.get("status"), status));
            }
            return condition;
        };
    }

    private static PageRequest pageOf(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), sort);
    }

    private static AppException notFound() {
        return new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy bài viết");
    }
}
