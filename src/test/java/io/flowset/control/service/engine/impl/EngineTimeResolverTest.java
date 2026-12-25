/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineProperties;
import io.flowset.control.service.engine.EngineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Registration of engine time")
class EngineTimeResolverTest {

    private static final UUID ENGINE_ID = UUID.fromString("0f1c2a3b-0000-4000-8000-000000000001");
    private static final long ENGINE_AHEAD_MILLIS = 60_000L;

    private EngineService engineService;
    private EngineProperties engineProperties;
    private EngineTimeResolver resolver;

    @BeforeEach
    void setUp() {
        engineService = mock(EngineService.class);
        when(engineService.findEngineByUuid(ENGINE_ID)).thenReturn(mock(BpmEngine.class));

        engineProperties = mock(EngineProperties.class);
        when(engineProperties.getOffsetLifetimeInMillis()).thenReturn(10_000L);

        resolver = new EngineTimeResolver(engineService, engineProperties);
    }

    @Test
    @DisplayName("Offset is registered when the engine responds")
    void givenRespondingEngine_whenRegisterEngineTime_thenOffsetRegistered() {
        // given, when
        resolver.registerEngineTime(ENGINE_ID, this::respondWithEngineDate);

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        assertThat(resolver.isActual(ENGINE_ID)).isTrue();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isBetween(58_000L, 62_000L);
        assertThat(resolver.getEngineTimeInMillis(ENGINE_ID)).isNotNull();
    }

    @Test
    @DisplayName("Engine stays registered with the mark of an error when the call fails")
    void givenFailingEngine_whenRegisterEngineTime_thenErrorRegisteredAndExceptionRethrown() {
        // given, when
        assertThatThrownBy(() -> resolver.registerEngineTime(ENGINE_ID, EngineTimeResolverTest::fail))
                .isInstanceOf(IllegalStateException.class);

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
        assertThat(resolver.isActual(ENGINE_ID)).isTrue();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isNull();
        assertThat(resolver.getEngineTimeInMillis(ENGINE_ID)).isNull();
    }

    @Test
    @DisplayName("Mark of an error replaces the offset registered before")
    void givenRegisteredOffset_whenCallFails_thenOffsetNoLongerReturned() {
        // given
        resolver.registerEngineTime(ENGINE_ID, this::respondWithEngineDate);

        // when
        assertThatThrownBy(() -> resolver.registerEngineTime(ENGINE_ID, EngineTimeResolverTest::fail))
                .isInstanceOf(IllegalStateException.class);

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isNull();
    }

    @Test
    @DisplayName("Engine is not called again while the mark of an error is actual")
    void givenActualError_whenActualizeEngineTime_thenEngineNotCalled() {
        // given
        AtomicInteger calls = new AtomicInteger();
        Consumer<BpmEngine> failingAction = engine -> {
            calls.incrementAndGet();
            resolver.registerEngineTime(ENGINE_ID, EngineTimeResolverTest::fail);
        };
        resolver.actualizeEngineTime(ENGINE_ID, failingAction);

        // when
        resolver.actualizeEngineTime(ENGINE_ID, failingAction);

        // then
        assertThat(calls).hasValue(1);
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
    }

    @Test
    @DisplayName("Engine is called again and its offset is registered when the mark of an error expires")
    void givenExpiredError_whenActualizeEngineTime_thenOffsetRegistered() {
        // given
        when(engineProperties.getOffsetLifetimeInMillis()).thenReturn(0L);
        resolver.actualizeEngineTime(ENGINE_ID, engine -> resolver.registerEngineTime(ENGINE_ID, EngineTimeResolverTest::fail));
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
        assertThat(resolver.isActual(ENGINE_ID)).isFalse();

        // when
        resolver.actualizeEngineTime(ENGINE_ID, engine -> resolver.registerEngineTime(ENGINE_ID, this::respondWithEngineDate));

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isNotNull();
    }

    @Test
    @DisplayName("Error is registered when the actualization fails before the engine is called")
    void givenActionFailingBeforeCall_whenActualizeEngineTime_thenErrorRegistered() {
        // given, when
        resolver.actualizeEngineTime(ENGINE_ID, engine -> {
            throw new IllegalStateException("No client for the engine");
        });

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
    }

    @Test
    @DisplayName("Engine registered as not supported is not actualized until it is invalidated")
    void givenNotSupportedEngine_whenActualizeEngineTime_thenEngineNotCalledUntilInvalidated() {
        // given
        when(engineProperties.getOffsetLifetimeInMillis()).thenReturn(0L);
        resolver.registerUnsupported(ENGINE_ID);
        AtomicInteger calls = new AtomicInteger();

        // when
        resolver.actualizeEngineTime(ENGINE_ID, engine -> calls.incrementAndGet());

        // then
        assertThat(calls).hasValue(0);
        assertThat(resolver.isStoredUnsupported(ENGINE_ID)).isTrue();
        assertThat(resolver.isActual(ENGINE_ID)).isTrue();
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isNull();

        // when
        resolver.invalidate(ENGINE_ID);
        resolver.actualizeEngineTime(ENGINE_ID, engine -> calls.incrementAndGet());

        // then
        assertThat(calls).hasValue(1);
        assertThat(resolver.isStoredUnsupported(ENGINE_ID)).isFalse();
    }

    @Test
    @DisplayName("Registration is removed when the engine no longer exists")
    void givenDeletedEngine_whenActualizeEngineTime_thenEngineUnregistered() {
        // given
        when(engineProperties.getOffsetLifetimeInMillis()).thenReturn(0L);
        assertThatThrownBy(() -> resolver.registerEngineTime(ENGINE_ID, EngineTimeResolverTest::fail))
                .isInstanceOf(IllegalStateException.class);
        when(engineService.findEngineByUuid(ENGINE_ID)).thenReturn(null);

        // when
        resolver.actualizeEngineTime(ENGINE_ID, engine -> {
        });

        // then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        assertThat(resolver.isActual(ENGINE_ID)).isFalse();
    }

    @Test
    @DisplayName("Engine that was never called is neither registered nor unavailable")
    void givenUnknownEngine_whenCheck_thenNotUnavailable() {
        // given, when, then
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        assertThat(resolver.isActual(ENGINE_ID)).isFalse();
        assertThat(resolver.getEngineOffsetInMillis(ENGINE_ID)).isNull();
    }

    private ResponseEntity<String> respondWithEngineDate() {
        HttpHeaders headers = new HttpHeaders();
        headers.setDate(System.currentTimeMillis() + ENGINE_AHEAD_MILLIS);
        return ResponseEntity.ok().headers(headers).body("ok");
    }

    private static ResponseEntity<String> fail() {
        throw new IllegalStateException("Engine is down");
    }
}
