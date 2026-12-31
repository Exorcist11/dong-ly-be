package com.dongly.modules.article.repository;

import com.dongly.modules.article.entity.ArticleImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ArticleImageRepository extends JpaRepository<ArticleImage, UUID> {
}
