package com.dongly.modules.booking.service;

import com.dongly.modules.booking.dto.OnlineBookingNotice;
import com.dongly.modules.booking.entity.Booking;
import com.dongly.modules.booking.repository.BookingItemRepository;
import com.dongly.modules.booking.repository.BookingRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Báo cho nhân viên biết ngay khi khách đặt vé trên web.
 *
 * <p>Kênh SSE chỉ mang tín hiệu "có đơn mới", không kèm dữ liệu khách. CRM nhận tín hiệu rồi gọi API đọc danh sách,
 * nên khóa tài khoản hay thu quyền có hiệu lực ngay dù kết nối còn mở. Kết nối giữ trong bộ nhớ của một tiến trình;
 * nếu sau này chạy nhiều bản backend, CRM vẫn nhận được đơn nhờ tự hỏi lại định kỳ.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OnlineBookingNoticeService {

    /** Phát ra trong giao dịch giữ ghế; chỉ báo khi giao dịch đã lưu xong. */
    public record OnlineBookingHeld(String bookingCode) {}

    static final int MAX_CONNECTIONS = 200;
    private static final Duration RECENT = Duration.ofHours(24);
    private static final int RECENT_LIMIT = 20;
    /** Đóng định kỳ để kết nối mới phải xác thực lại. */
    private static final long CONNECTION_MS = Duration.ofMinutes(10).toMillis();
    private static final int HEARTBEAT_SECONDS = 20;

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;

    private final Queue<SseEmitter> emitters = new ConcurrentLinkedQueue<>();
    /** Ghi ra mạng ở luồng riêng để máy nhân viên mạng chậm không làm khách phải chờ khi đặt vé. */
    private final ScheduledExecutorService sender = createSender();

    @Transactional(readOnly = true)
    public List<OnlineBookingNotice> findRecent() {
        List<Booking> bookings = bookingRepository.findRecentOnline(
                OffsetDateTime.now().minus(RECENT), PageRequest.of(0, RECENT_LIMIT));
        if (bookings.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<String>> seats = new HashMap<>();
        for (Object[] row : bookingItemRepository.findSeatCodes(bookings.stream().map(Booking::getId).toList())) {
            seats.computeIfAbsent((UUID) row[0], id -> new ArrayList<>()).add((String) row[1]);
        }
        return bookings.stream()
                .map(b -> OnlineBookingNotice.from(b, seats.getOrDefault(b.getId(), List.of())))
                .toList();
    }

    public SseEmitter subscribe() {
        return register(new SseEmitter(CONNECTION_MS));
    }

    SseEmitter register(SseEmitter emitter) {
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> emitters.remove(emitter));
        emitters.add(emitter);
        while (emitters.size() > MAX_CONNECTIONS) {
            SseEmitter oldest = emitters.poll();
            if (oldest != null) {
                close(oldest);
            }
        }
        sender.execute(() -> send(emitter, SseEmitter.event().name("ready").data("")));
        return emitter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onHeld(OnlineBookingHeld event) {
        log.info("Khách đặt vé trên web: {}, báo cho {} kết nối CRM", event.bookingCode(), emitters.size());
        sender.execute(() -> emitters.forEach(e -> send(e, SseEmitter.event().name("booking").data(""))));
    }

    int connectionCount() {
        return emitters.size();
    }

    /** Đóng trước khi máy chủ chờ các request đang chạy, nếu không mỗi lần deploy sẽ phải đợi hết hạn chờ. */
    @EventListener(ContextClosedEvent.class)
    @PreDestroy
    void closeAll() {
        sender.shutdownNow();
        emitters.forEach(this::close);
        emitters.clear();
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (Exception e) {
            // Máy nhân viên đã đóng tab hoặc mất mạng. Máy chủ web tự dọn kết nối; đóng thêm lần nữa ở đây
            // sẽ ném ngoại lệ và làm những người còn lại không nhận được thông báo.
            emitters.remove(emitter);
        }
    }

    private void close(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (RuntimeException e) {
            log.debug("Kết nối thông báo đã đóng từ trước", e);
        }
    }

    private ScheduledExecutorService createSender() {
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("booking-notice").factory());
        executor.scheduleAtFixedRate(
                () -> emitters.forEach(e -> send(e, SseEmitter.event().comment("ping"))),
                HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
        return executor;
    }
}
