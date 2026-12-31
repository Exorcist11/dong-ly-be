package com.dongly.modules.booking.service;

import com.dongly.modules.booking.service.OnlineBookingNoticeService.OnlineBookingHeld;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class OnlineBookingNoticeServiceTest {

    private final OnlineBookingNoticeService service = new OnlineBookingNoticeService(null, null);

    @AfterEach
    void close() {
        service.closeAll();
    }

    @Test
    @DisplayName("Một máy mất kết nối không làm những máy khác mất thông báo")
    void deadConnection_doesNotBlockOthers() throws Exception {
        SseEmitter dead = service.register(mock(SseEmitter.class));
        SseEmitter alive = service.register(mock(SseEmitter.class));
        verify(alive, timeout(2000).times(1)).send(any(SseEmitter.SseEventBuilder.class));
        doThrow(new IOException("Broken pipe")).when(dead).send(any(SseEmitter.SseEventBuilder.class));
        doThrow(new IllegalStateException("đã đóng")).when(dead).complete();
        doThrow(new IllegalStateException("đã đóng")).when(dead).completeWithError(any());

        service.onHeld(new OnlineBookingHeld("DL-1"));
        verify(alive, timeout(2000).times(2)).send(any(SseEmitter.SseEventBuilder.class));
        service.onHeld(new OnlineBookingHeld("DL-2"));
        verify(alive, timeout(2000).times(3)).send(any(SseEmitter.SseEventBuilder.class));

        assertThat(service.connectionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Quá giới hạn kết nối thì đóng kết nối cũ nhất")
    void tooManyConnections_closesOldest() {
        SseEmitter oldest = service.register(mock(SseEmitter.class));
        for (int i = 0; i < OnlineBookingNoticeService.MAX_CONNECTIONS; i++) {
            service.register(mock(SseEmitter.class));
        }

        verify(oldest).complete();
        assertThat(service.connectionCount()).isEqualTo(OnlineBookingNoticeService.MAX_CONNECTIONS);
    }
}
