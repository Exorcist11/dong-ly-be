package com.dongly.modules.article.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "article_images")
@Getter
@NoArgsConstructor
public class ArticleImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "content", nullable = false, updatable = false)
    private byte[] content;

    @Column(name = "content_type", nullable = false, updatable = false, length = 30)
    private String contentType;

    @Column(name = "created_by", updatable = false, length = 50)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    public ArticleImage(byte[] content, String contentType, String createdBy) {
        this.content = content;
        this.contentType = contentType;
        this.createdBy = createdBy;
    }
}
