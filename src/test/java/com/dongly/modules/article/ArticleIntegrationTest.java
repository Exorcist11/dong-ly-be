package com.dongly.modules.article;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.article.dto.ArticleResponse;
import com.dongly.modules.article.dto.PublicArticleResponse;
import com.dongly.modules.article.dto.SaveArticleRequest;
import com.dongly.modules.article.entity.ArticleCategory;
import com.dongly.modules.article.entity.ArticleStatus;
import com.dongly.modules.article.service.ArticleImageService;
import com.dongly.modules.article.service.ArticleService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.dongly.modules.article.entity.ArticleStatus.DRAFT;
import static com.dongly.modules.article.entity.ArticleStatus.PUBLISHED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ArticleIntegrationTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};

    @Autowired private MockMvc mockMvc;
    @Autowired private ArticleService articleService;
    @Autowired private ArticleImageService imageService;

    @Test
    @DisplayName("Khách chỉ thấy bài đã đăng, không thấy bản nháp, bài đã gỡ và tên nhân viên")
    void visitor_seesOnlyPublished() throws Exception {
        ArticleResponse article = articleService.create(request("Đổi quy định hủy vé", DRAFT, null), "nhan_vien");
        mockMvc.perform(get("/api/v1/public/articles/" + article.slug())).andExpect(status().isNotFound());
        assertThat(publicSlugs()).doesNotContain(article.slug());

        article = articleService.update(article.id(), request("Đổi quy định hủy vé", PUBLISHED, article.version()), "nhan_vien");
        mockMvc.perform(get("/api/v1/public/articles/doi-quy-dinh-huy-ve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("## Nội dung"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("nhan_vien"))));
        assertThat(publicSlugs()).contains(article.slug());

        articleService.update(article.id(), request("Đổi quy định hủy vé", DRAFT, article.version()), "nhan_vien");
        mockMvc.perform(get("/api/v1/public/articles/" + article.slug())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Đường dẫn không trùng, đổi theo tiêu đề khi còn nháp và cố định sau khi đăng")
    void slug_isUniqueAndStableAfterPublish() {
        ArticleResponse first = articleService.create(request("Lịch chạy Tết", PUBLISHED, null), "a");
        ArticleResponse second = articleService.create(request("Lịch chạy Tết!", DRAFT, null), "a");
        assertThat(second.slug()).isEqualTo(first.slug() + "-2");

        second = articleService.update(second.id(), request("Giá vé Tết", DRAFT, second.version()), "a");
        assertThat(second.slug()).isEqualTo("gia-ve-tet");

        var publishedAt = first.publishedAt();
        first = articleService.update(first.id(), request("Lịch chạy Tết 2027", PUBLISHED, first.version()), "a");
        assertThat(first.slug()).isEqualTo("lich-chay-tet");
        assertThat(first.publishedAt()).isEqualTo(publishedAt);
        assertThat(articleService.create(request("???", DRAFT, null), "a").slug()).startsWith("bai-viet");
    }

    @Test
    @DisplayName("Sửa từ bản cũ thì bị từ chối, không ghi đè bài người khác vừa sửa")
    void staleVersion_isRejected() {
        ArticleResponse opened = articleService.create(request("Bài A", DRAFT, null), "a");
        articleService.update(opened.id(), request("Bài A sửa", DRAFT, opened.version()), "b");
        for (Long version : new Long[]{opened.version(), null}) {
            assertThatThrownBy(() -> articleService.update(opened.id(), request("Bài A cũ", DRAFT, version), "a"))
                    .isInstanceOfSatisfying(AppException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_ALREADY_EXISTS));
        }
    }

    @Test
    @DisplayName("Đăng bài cần đủ mô tả và nội dung, bản nháp thì không")
    void publish_requiresSummaryAndContent() {
        SaveArticleRequest draft = new SaveArticleRequest("Bài trống", ArticleCategory.NEWS, " ", null, null, DRAFT, null);
        assertThat(articleService.create(draft, "a").summary()).isEmpty();
        assertThatThrownBy(() -> articleService.create(
                new SaveArticleRequest("Bài trống", ArticleCategory.NEWS, "Mô tả", " ", null, PUBLISHED, null), "a"))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> articleService.create(
                new SaveArticleRequest("Bài", ArticleCategory.NEWS, "", "", UUID.randomUUID(), DRAFT, null), "a"))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Tìm theo tiêu đề coi % là chữ thường, lọc theo loại và trạng thái")
    void search_escapesWildcards() {
        ArticleResponse article = articleService.create(request("Giảm 20% vé Tết", DRAFT, null), "a");
        articleService.create(request("Giảm 20 nghìn", DRAFT, null), "a");
        assertThat(articleService.search("20%", ArticleCategory.POLICY, DRAFT, 0, 10).getContent())
                .extracting(ArticleResponse::id).containsExactly(article.id());
        assertThat(articleService.search("20%", ArticleCategory.NEWS, null, 0, 10).getContent()).isEmpty();
    }

    @Test
    @WithMockUser(authorities = "ARTICLE_MANAGE")
    @DisplayName("Tải ảnh: nhận theo nội dung file, từ chối SVG và file giả đuôi ảnh")
    void upload_checksRealType() throws Exception {
        mockMvc.perform(multipart("/api/v1/articles/images").file(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG)))
                .andExpect(status().isCreated());
        for (String fake : List.of("<svg onload=alert(1)>", "<html>", "")) {
            mockMvc.perform(multipart("/api/v1/articles/images")
                            .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", fake.getBytes())))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(multipart("/api/v1/articles/images")).andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/public/article-images/" + imageService.upload(JPEG, "a")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(JPEG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
    }

    @Test
    @WithMockUser(authorities = {"BOOKING_MANAGE", "TRIP_MANAGE"})
    @DisplayName("Thiếu quyền ARTICLE_MANAGE thì không xem nháp, không đăng bài, không tải ảnh")
    void withoutPermission_isForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/articles")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/articles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"a\",\"category\":\"NEWS\",\"status\":\"DRAFT\"}")).andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/articles/images").file(new MockMultipartFile("file", JPEG)))
                .andExpect(status().isForbidden());
    }

    private static SaveArticleRequest request(String title, ArticleStatus status, Long version) {
        return new SaveArticleRequest(title, ArticleCategory.POLICY, "Mô tả ngắn", "## Nội dung", null, status, version);
    }

    private List<String> publicSlugs() {
        return articleService.searchPublished(ArticleCategory.POLICY, 0, 50).stream().map(PublicArticleResponse::slug).toList();
    }
}
