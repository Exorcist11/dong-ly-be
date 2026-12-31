-- V11__grant_default_permissions_to_operator_and_staff.sql
-- Cấp quyền mặc định cho OPERATOR và STAFF theo bảng RBAC trong docs/project-overview.md (mục 9).
-- Trước migration này hai vai trò hệ thống gần như chưa có quyền nào nên không dùng được nghiệp vụ của mình.
-- Bỏ qua vai trò đã được quản trị viên tự cấu hình (đã có quyền nào ngoài nhóm PAYMENT do V10 cấp).

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON (
       (r.code = 'OPERATOR' AND p.code IN (
            'ROUTE_READ', 'ROUTE_MANAGE', 'FLEET_READ', 'FLEET_MANAGE',
            'TRIP_READ', 'TRIP_MANAGE', 'BOOKING_READ'))
    OR (r.code = 'STAFF' AND p.code IN (
            'ROUTE_READ', 'TRIP_READ', 'BOOKING_READ', 'BOOKING_MANAGE', 'TICKET_READ'))
)
WHERE NOT EXISTS (
    SELECT 1
    FROM role_permissions existing
    JOIN permissions ep ON ep.id = existing.permission_id
    WHERE existing.role_id = r.id
      AND ep.module <> 'PAYMENT'
)
ON CONFLICT (role_id, permission_id) DO NOTHING;
