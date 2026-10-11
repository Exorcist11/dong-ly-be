-- V9__create_multigateway_payment_tables_and_columns.sql
-- Nâng cấp bảng payments hỗ trợ đa cổng thanh toán trực tuyến (VNPay, VietQR, Mock,...)

-- 1. Bổ sung các cột thông tin cổng thanh toán & kiểm soát giao dịch
ALTER TABLE payments ADD COLUMN IF NOT EXISTS gateway_provider VARCHAR(50);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS gateway_transaction_id VARCHAR(100);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS payment_url TEXT;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS expired_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS raw_callback_payload TEXT;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS failure_reason TEXT;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- 2. Cho phép paid_at nullable vì khi giao dịch ở trạng thái PENDING thì chưa có thời điểm trả tiền
ALTER TABLE payments ALTER COLUMN paid_at DROP NOT NULL;

-- 3. Cập nhật ràng buộc trạng thái giao dịch
ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payments_status;
ALTER TABLE payments ADD CONSTRAINT chk_payments_status 
    CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'EXPIRED', 'CANCELLED', 'REFUNDED'));

-- 4. Cập nhật ràng buộc phương thức thanh toán
ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payments_method;
ALTER TABLE payments ADD CONSTRAINT chk_payments_method 
    CHECK (payment_method IN ('CASH', 'BANK_TRANSFER', 'VIETQR', 'ONLINE_GATEWAY', 'VNPAY', 'MOCK'));

-- 5. Bổ sung các chỉ mục phục vụ truy vấn và kiểm soát trùng lặp
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_idempotency_key 
    ON payments (idempotency_key) 
    WHERE idempotency_key IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_transaction_code 
    ON payments (transaction_code) 
    WHERE transaction_code IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_payments_gateway_provider 
    ON payments (gateway_provider);

CREATE INDEX IF NOT EXISTS idx_payments_gateway_transaction_id 
    ON payments (gateway_transaction_id);

CREATE INDEX IF NOT EXISTS idx_payments_status_expired 
    ON payments (status, expired_at);
