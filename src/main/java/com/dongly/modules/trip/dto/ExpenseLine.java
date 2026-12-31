package com.dongly.modules.trip.dto;

import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.TripExpense;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ExpenseLine(
        @NotNull(message = "Thiếu loại chi phí")
        ExpenseCategory category,

        @NotNull(message = "Thiếu số tiền")
        @PositiveOrZero(message = "Số tiền không được âm")
        @Digits(integer = 9, fraction = 0, message = "Số tiền phải là số nguyên, dưới 1 tỷ đồng")
        BigDecimal amount,

        @Size(max = 255, message = "Ghi chú tối đa 255 ký tự")
        String note
) {
    public static ExpenseLine from(TripExpense expense) {
        return new ExpenseLine(expense.getCategory(), expense.getAmount(), expense.getNote());
    }
}
