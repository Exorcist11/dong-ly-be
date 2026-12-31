-- V14__create_articles.sql
-- Tin tức, chính sách, khuyến mãi, thông báo cho trang web của khách. Nội dung lưu dạng Markdown.
-- Ảnh lưu ngay trong cơ sở dữ liệu để đi cùng bản sao lưu; CRM đã thu nhỏ ảnh trước khi tải lên.

CREATE TABLE IF NOT EXISTS article_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    content BYTEA NOT NULL,
    content_type VARCHAR(30) NOT NULL,
    created_by VARCHAR(50),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS articles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug VARCHAR(170) NOT NULL,
    title VARCHAR(150) NOT NULL,
    category VARCHAR(20) NOT NULL,
    summary VARCHAR(300) NOT NULL DEFAULT '',
    content TEXT NOT NULL DEFAULT '',
    cover_image_id UUID,
    status VARCHAR(20) NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    created_by VARCHAR(50),
    updated_by VARCHAR(50),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_articles_slug UNIQUE (slug),
    CONSTRAINT fk_articles_cover_image FOREIGN KEY (cover_image_id) REFERENCES article_images (id) ON DELETE RESTRICT,
    CONSTRAINT chk_articles_published CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS idx_articles_status_published_at ON articles (status, published_at DESC);

INSERT INTO permissions (id, code, name, description, module, action)
VALUES
    (gen_random_uuid(), 'ARTICLE_MANAGE', 'Quản lý tin tức', 'Quyền soạn, đăng, gỡ và xóa bài viết trên trang web của khách', 'ARTICLE', 'MANAGE')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('ADMIN', 'OPERATOR', 'STAFF')
  AND p.code = 'ARTICLE_MANAGE'
ON CONFLICT (role_id, permission_id) DO NOTHING;
