-- V10__create_counter_payment_and_refund_audit.sql
-- Bổ sung bảng nhật ký audit thanh toán & hoàn tiền thủ công (payment_audit_logs)
-- Seed thêm quyền PAYMENT_MANAGE vào hệ thống RBAC

-- 1. Tạo bảng payment_audit_logs ghi vết toàn bộ hành động nhạy cảm trên giao dịch
CREATE TABLE IF NOT EXISTS payment_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    action VARCHAR(50) NOT NULL, -- COUNTER_PAYMENT, VIETQR_CONFIRM, MANUAL_REFUND, STATUS_SYNC
    from_status VARCHAR(20),
    to_status VARCHAR(20) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    performed_by VARCHAR(50) NOT NULL,
    reference_code VARCHAR(100),
    reason TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payment_audit_payment_id ON payment_audit_logs (payment_id);
CREATE INDEX IF NOT EXISTS idx_payment_audit_booking_id ON payment_audit_logs (booking_id);
CREATE INDEX IF NOT EXISTS idx_payment_audit_action ON payment_audit_logs (action);
CREATE INDEX IF NOT EXISTS idx_payment_audit_created_at ON payment_audit_logs (created_at);

-- 2. Seed quyền PAYMENT_MANAGE và PAYMENT_READ vào permissions
INSERT INTO permissions (id, code, name, description, module, action)
VALUES
    (gen_random_uuid(), 'PAYMENT_MANAGE', 'Quản lý thanh toán & hoàn tiền', 'Quyền thu tiền tại quầy, duyệt VietQR và ghi nhận hoàn tiền thủ công', 'PAYMENT', 'MANAGE'),
    (gen_random_uuid(), 'PAYMENT_READ', 'Tra cứu giao dịch thanh toán', 'Quyền xem danh sách, chi tiết và nhật ký thanh toán', 'PAYMENT', 'READ')
ON CONFLICT (code) DO UPDATE
SET module = EXCLUDED.module,
    action = EXCLUDED.action,
    name = EXCLUDED.name,
    description = EXCLUDED.description;

-- 3. Gán quyền cho vai trò ADMIN và STAFF
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('ADMIN', 'STAFF')
  AND p.code IN ('PAYMENT_MANAGE', 'PAYMENT_READ')
ON CONFLICT (role_id, permission_id) DO NOTHING;
