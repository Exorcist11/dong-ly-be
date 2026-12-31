package com.dongly.modules.article.service;

import java.text.Normalizer;
import java.util.Locale;

/** Đường dẫn bài viết lấy từ tiêu đề, ví dụ "Lịch chạy Tết 2027" thành "lich-chay-tet-2027". */
final class ArticleSlug {

    private ArticleSlug() {
    }

    static String of(String title) {
        String slug = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return slug.isEmpty() ? "bai-viet" : slug;
    }
}
