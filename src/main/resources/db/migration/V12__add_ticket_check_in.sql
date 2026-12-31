-- V12__add_ticket_check_in.sql
-- Soát vé lên xe: lưu người soát và thêm quyền riêng để có thể cấp cho phụ xe mà không kèm quyền bán vé.

ALTER TABLE tickets ADD COLUMN IF NOT EXISTS checked_in_by VARCHAR(50);

INSERT INTO permissions (id, code, name, description, module, action)
VALUES
    (gen_random_uuid(), 'TICKET_CHECK_IN', 'Soát vé lên xe', 'Quyền quét mã QR, xác nhận hoặc hoàn tác khách lên xe', 'TICKET', 'CHECK_IN')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('ADMIN', 'OPERATOR', 'STAFF')
  AND p.code = 'TICKET_CHECK_IN'
ON CONFLICT (role_id, permission_id) DO NOTHING;
