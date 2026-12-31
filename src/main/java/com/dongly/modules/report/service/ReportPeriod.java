package com.dongly.modules.report.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Kỳ báo cáo tính cả hai đầu, theo ngày Việt Nam. */
record ReportPeriod(LocalDate from, LocalDate to) {

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_DAYS = 366;

    ReportPeriod {
        if (to.isBefore(from)) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "Mỗi báo cáo tối đa " + MAX_DAYS + " ngày");
        }
    }

    OffsetDateTime start() {
        return from.atStartOfDay(VIETNAM).toOffsetDateTime();
    }

    /** Thời điểm ngay sau kỳ báo cáo. */
    OffsetDateTime end() {
        return to.plusDays(1).atStartOfDay(VIETNAM).toOffsetDateTime();
    }

    static String describe(LocalDate from, LocalDate to) {
        return "Từ " + from.format(DAY) + " đến " + to.format(DAY);
    }
}
