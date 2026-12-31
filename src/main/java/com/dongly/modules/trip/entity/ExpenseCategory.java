package com.dongly.modules.trip.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Loại chi phí của chuyến, theo thứ tự hiển thị trên bảng nhập. */
@Getter
@RequiredArgsConstructor
public enum ExpenseCategory {
    FUEL("Xăng dầu"),
    TOLL("Cầu đường"),
    DRIVER_WAGE("Lương tài xế"),
    ASSISTANT_WAGE("Lương phụ xe"),
    STATION_FEE("Phí bến bãi"),
    MEAL("Ăn uống"),
    REPAIR("Sửa chữa"),
    OTHER("Chi phí khác");

    private final String label;
}
