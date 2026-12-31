package com.dongly.modules.article.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.article.entity.ArticleImage;
import com.dongly.modules.article.repository.ArticleImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ArticleImageService {

    private final ArticleImageRepository imageRepository;

    @Transactional
    public UUID upload(byte[] content, String username) {
        return imageRepository.save(new ArticleImage(content, detectType(content), username)).getId();
    }

    @Transactional(readOnly = true)
    public ArticleImage get(UUID id) {
        return imageRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy ảnh"));
    }

    /** Xét nội dung file, không tin tên file hay loại do trình duyệt khai. SVG bị từ chối vì chứa được mã script. */
    private static String detectType(byte[] content) {
        if (startsWith(content, 0, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (startsWith(content, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (content.length > 12 && "RIFF".equals(ascii(content, 0)) && "WEBP".equals(ascii(content, 8))) {
            return "image/webp";
        }
        throw new AppException(ErrorCode.INVALID_ARGUMENT, "Chỉ nhận ảnh JPG, PNG hoặc WebP");
    }

    private static boolean startsWith(byte[] content, int offset, int... expected) {
        if (content.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((content[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static String ascii(byte[] content, int offset) {
        return new String(Arrays.copyOfRange(content, offset, offset + 4), StandardCharsets.US_ASCII);
    }
}
