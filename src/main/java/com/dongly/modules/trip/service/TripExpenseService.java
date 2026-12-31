package com.dongly.modules.trip.service;

import com.dongly.common.exception.AppException;
import com.dongly.common.exception.ErrorCode;
import com.dongly.modules.trip.dto.ExpenseLine;
import com.dongly.modules.trip.dto.SaveTripExpensesRequest;
import com.dongly.modules.trip.dto.TripExpenseSheetResponse;
import com.dongly.modules.trip.entity.ExpenseCategory;
import com.dongly.modules.trip.entity.Trip;
import com.dongly.modules.trip.entity.TripExpense;
import com.dongly.modules.trip.repository.TripExpenseRepository;
import com.dongly.modules.trip.repository.TripRepository;
import com.dongly.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** Nhập và xem chi phí từng chuyến. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TripExpenseService {

    private final TripRepository tripRepository;
    private final TripExpenseRepository expenseRepository;
    private final TripRevenueReader revenueReader;

    @Transactional(readOnly = true)
    public TripExpenseSheetResponse getSheet(UUID tripId, CurrentUser user) {
        Trip trip = tripRepository.findByIdWithDetails(tripId).orElseThrow(TripExpenseService::tripNotFound);
        return toSheet(trip, expenseRepository.findByTripId(tripId), user);
    }

    @Transactional
    public TripExpenseSheetResponse save(UUID tripId, SaveTripExpensesRequest request, CurrentUser user) {
        // Khóa chuyến để hai người lưu cùng lúc thì người sau thấy số của người trước
        Trip trip = tripRepository.findByIdForUpdate(tripId).orElseThrow(TripExpenseService::tripNotFound);
        List<TripExpense> existing = expenseRepository.findByTripId(tripId);
        if (!revisionOf(existing).equals(request.revision())) {
            throw new AppException(ErrorCode.RESOURCE_ALREADY_EXISTS,
                    "Chi phí của chuyến vừa được người khác thay đổi. Hãy mở lại để xem số mới nhất");
        }

        Map<ExpenseCategory, ExpenseLine> wanted = new EnumMap<>(ExpenseCategory.class);
        for (ExpenseLine line : request.expenses()) {
            if (wanted.put(line.category(), line) != null) {
                throw new AppException(ErrorCode.INVALID_ARGUMENT,
                        "Loại chi phí bị lặp: " + line.category().getLabel());
            }
        }

        String username = user == null ? null : user.username();
        List<TripExpense> saved = new ArrayList<>();
        for (TripExpense expense : existing) {
            ExpenseLine line = wanted.remove(expense.getCategory());
            if (line == null) {
                expenseRepository.delete(expense);
                continue;
            }
            String note = clean(line.note());
            if (expense.getAmount().compareTo(line.amount()) != 0 || !Objects.equals(expense.getNote(), note)) {
                expense.setAmount(line.amount());
                expense.setNote(note);
                expense.setUpdatedBy(username);
            }
            saved.add(expense);
        }
        for (ExpenseLine line : wanted.values()) {
            saved.add(expenseRepository.save(TripExpense.builder().trip(trip).category(line.category())
                    .amount(line.amount()).note(clean(line.note())).createdBy(username).updatedBy(username).build()));
        }
        expenseRepository.flush();
        log.info("{} cập nhật chi phí chuyến {}: {} -> {}", username, trip.getCode(), total(existing), total(saved));
        return toSheet(trip, saved, user);
    }

    private TripExpenseSheetResponse toSheet(Trip trip, List<TripExpense> expenses, CurrentUser user) {
        boolean canSeeRevenue = user != null && user.hasPermission("PAYMENT_READ");
        TripExpense latest = expenses.stream().max(Comparator.comparing(TripExpense::getUpdatedAt)).orElse(null);
        return new TripExpenseSheetResponse(
                trip.getId(),
                trip.getCode(),
                trip.getRoute().getName(),
                trip.getDepartureTime(),
                toLines(expenses),
                total(expenses),
                canSeeRevenue
                        ? revenueReader.netByTrip(List.of(trip.getId())).getOrDefault(trip.getId(), BigDecimal.ZERO)
                        : null,
                revisionOf(expenses),
                latest == null ? null : latest.getUpdatedBy(),
                latest == null ? null : latest.getUpdatedAt(),
                findPrevious(trip));
    }

    private TripExpenseSheetResponse.Previous findPrevious(Trip trip) {
        return expenseRepository
                .findPreviousTripIdsWithExpenses(trip.getId(), trip.getRoute().getId(), trip.getDepartureTime(), Limit.of(1))
                .stream().findFirst()
                .map(expenseRepository::findByTripId)
                .map(expenses -> {
                    Trip previous = expenses.get(0).getTrip();
                    return new TripExpenseSheetResponse.Previous(
                            previous.getCode(), previous.getDepartureTime(), toLines(expenses));
                })
                .orElse(null);
    }

    private static List<ExpenseLine> toLines(List<TripExpense> expenses) {
        return expenses.stream().sorted(Comparator.comparing(TripExpense::getCategory)).map(ExpenseLine::from).toList();
    }

    private static BigDecimal total(List<TripExpense> expenses) {
        return expenses.stream().map(TripExpense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Dấu vết của nội dung bảng: bất kỳ số tiền, ghi chú hay dòng nào đổi thì giá trị này đổi. */
    private static String revisionOf(List<TripExpense> expenses) {
        String content = expenses.stream()
                .sorted(Comparator.comparing(TripExpense::getCategory))
                .map(e -> e.getCategory() + "|" + e.getAmount().stripTrailingZeros().toPlainString() + "|" + e.getNote())
                .collect(Collectors.joining("\n"));
        return UUID.nameUUIDFromBytes(content.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static String clean(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }

    private static AppException tripNotFound() {
        return new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy chuyến xe");
    }
}
