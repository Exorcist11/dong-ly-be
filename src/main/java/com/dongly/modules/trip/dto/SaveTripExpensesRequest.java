package com.dongly.modules.trip.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "Toàn bộ bảng chi phí của chuyến. Loại nào không gửi lên thì bị xóa khỏi bảng")
public record SaveTripExpensesRequest(
        @NotNull(message = "Thiếu danh sách chi phí")
        List<@NotNull @Valid ExpenseLine> expenses,

        @NotNull(message = "Thiếu mã phiên bản của bảng chi phí")
        @Schema(description = "Giá trị revision nhận được khi mở bảng, để không ghi đè số người khác vừa nhập")
        String revision
) {}
