-- V13__create_trip_expenses.sql
-- Chi phí từng chuyến (xăng dầu, cầu đường, lương...) để tính lãi lỗ. Mỗi chuyến có tối đa một dòng cho mỗi loại chi phí.
-- Quyền tách riêng vì bảng này có lương của tài xế và phụ xe: mặc định nhân viên bán vé (STAFF) không xem được.

CREATE TABLE IF NOT EXISTS trip_expenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL,
    category VARCHAR(30) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    note VARCHAR(255),
    created_by VARCHAR(50),
    updated_by VARCHAR(50),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_trip_expenses_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE RESTRICT,
    CONSTRAINT uq_trip_expenses_trip_category UNIQUE (trip_id, category),
    CONSTRAINT chk_trip_expenses_amount CHECK (amount >= 0)
);

INSERT INTO permissions (id, code, name, description, module, action)
VALUES
    (gen_random_uuid(), 'TRIP_EXPENSE_READ', 'Xem chi phí chuyến', 'Quyền xem chi phí từng chuyến, gồm cả lương tài xế và phụ xe', 'TRIP', 'EXPENSE_READ'),
    (gen_random_uuid(), 'TRIP_EXPENSE_MANAGE', 'Nhập chi phí chuyến', 'Quyền nhập và sửa chi phí từng chuyến', 'TRIP', 'EXPENSE_MANAGE')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('ADMIN', 'OPERATOR')
  AND p.code IN ('TRIP_EXPENSE_READ', 'TRIP_EXPENSE_MANAGE')
ON CONFLICT (role_id, permission_id) DO NOTHING;
