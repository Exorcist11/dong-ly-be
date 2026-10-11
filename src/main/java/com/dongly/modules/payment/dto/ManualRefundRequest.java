package com.dongly.modules.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Yêu cầu ghi nhận hoàn tiền thủ công cho đơn đặt vé đã hủy")
public class ManualRefundRequest {

    @NotNull(message = "ID đơn đặt vé không được để trống")
    @Schema(description = "ID đơn đặt vé cần hoàn tiền")
    private UUID bookingId;

    @NotNull(message = "Số tiền hoàn không được để trống")
    @DecimalMin(value = "0.01", message = "Số tiền hoàn phải lớn hơn 0")
    @Schema(description = "Số tiền thực tế hoàn lại cho khách hàng (VNĐ)", example = "200000")
    private BigDecimal refundAmount;

    @NotBlank(message = "Lý do hoàn tiền không được để trống")
    @Schema(description = "Lý do hoàn tiền (VD: Khách báo hủy trước 24h, điều hành đồng ý hoàn tiền)")
    private String reason;

    @Schema(description = "Mã tham chiếu chuyển khoản hoàn tiền hoặc số phiếu chi", example = "REF-20261011-001")
    private String refundReference;

    @Schema(description = "Ghi chú điều chỉnh hoàn tiền")
    private String note;
}
