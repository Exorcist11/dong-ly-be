package com.dongly.modules.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Yêu cầu nhân viên CRM xác nhận giao dịch chuyển khoản VietQR Static")
public class VietQrConfirmRequest {

    @NotNull(message = "ID đơn đặt vé không được để trống")
    @Schema(description = "ID đơn đặt vé")
    private UUID bookingId;

    @NotNull(message = "Số tiền thực nhận không được để trống")
    @Schema(description = "Số tiền thực nhận vào tài khoản ngân hàng nhà xe (VNĐ)", example = "250000")
    private BigDecimal transferredAmount;

    @NotBlank(message = "Mã tham chiếu ngân hàng không được để trống")
    @Schema(description = "Mã tham chiếu / Mã giao dịch ngân hàng do khách cung cấp hoặc đối soát trên sao kê", example = "FT261011998822")
    private String bankTransactionReference;

    @Schema(description = "Ghi chú đối soát của nhân viên")
    private String note;
}
