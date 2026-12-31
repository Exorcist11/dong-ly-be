package com.dongly.modules.dashboard.dto;

/**
 * Kỳ thống kê của dashboard, luôn kết thúc ở hết ngày hôm nay.
 */
public enum DashboardRange {
    TODAY(1),
    LAST_7_DAYS(7),
    LAST_30_DAYS(30);

    private final int days;

    DashboardRange(int days) {
        this.days = days;
    }

    public int days() {
        return days;
    }
}
