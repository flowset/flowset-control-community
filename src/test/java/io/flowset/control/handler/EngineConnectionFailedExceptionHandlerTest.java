/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.handler;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.exception.EngineConnectionFailedException;
import io.flowset.control.exception.EngineRequestTimeoutException;
import io.flowset.control.service.engine.EngineService;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.UiComponents;
import io.jmix.flowui.UiProperties;
import io.jmix.flowui.view.navigation.ViewNavigationSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Error message for an engine request timeout")
class EngineConnectionFailedExceptionHandlerTest {

    private Notifications notifications;
    private EngineService engineService;
    private Messages messages;
    private EngineConnectionFailedExceptionHandler handler;

    @BeforeEach
    void setUp() {
        notifications = mock(Notifications.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        engineService = mock(EngineService.class);
        messages = mock(Messages.class);
        handler = new EngineConnectionFailedExceptionHandler(notifications,
                mock(ViewNavigationSupport.class),
                mock(UiProperties.class),
                mock(Dialogs.class, org.mockito.Mockito.RETURNS_DEEP_STUBS),
                engineService,
                mock(UiComponents.class),
                messages);
    }

    @Test
    @DisplayName("A request timeout shows the timeout message with the read-timeout property instead of the unavailable engine message")
    void givenRequestTimeoutAndNoSelectedEngine_whenHandle_thenTimeoutMessageShown() {
        // given
        when(messages.getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.header"))
                .thenReturn("BPM engine response timeout");
        when(messages.getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.defaultDescription"))
                .thenReturn("The BPM engine did not respond within the configured timeout. You can increase the timeout in the 'spring.cloud.openfeign.client.config.default.read-timeout' property.");

        // when
        handler.handle(new EngineRequestTimeoutException("Read timed out", -1, "Read timed out"));

        // then
        verify(messages).getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.header");
        verify(messages).getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.defaultDescription");
        verify(notifications).create("BPM engine response timeout",
                "The BPM engine did not respond within the configured timeout. You can increase the timeout in the 'spring.cloud.openfeign.client.config.default.read-timeout' property.");
    }

    @Test
    @DisplayName("A request timeout names the engine URL in the timeout message")
    void givenRequestTimeoutAndSelectedEngine_whenHandle_thenTimeoutMessageWithUrlShown() {
        // given
        BpmEngine engine = mock(BpmEngine.class);
        when(engine.getBaseUrl()).thenReturn("http://localhost:8080/engine-rest");
        when(engineService.getSelectedEngine()).thenReturn(engine);
        when(messages.getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.header"))
                .thenReturn("BPM engine response timeout");
        when(messages.formatMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineRequestTimeout.engineDescription",
                "http://localhost:8080/engine-rest"))
                .thenReturn("The BPM engine by URL: http://localhost:8080/engine-rest did not respond within the configured timeout.");

        // when
        handler.handle(new EngineRequestTimeoutException("Read timed out", -1, "Read timed out"));

        // then
        verify(notifications).create("BPM engine response timeout",
                "The BPM engine by URL: http://localhost:8080/engine-rest did not respond within the configured timeout.");
    }

    @Test
    @DisplayName("An unreachable engine keeps the engine-not-available message")
    void givenConnectionFailure_whenHandle_thenEngineNotAvailableMessageShown() {
        // given
        when(messages.getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineNotAvailable.header"))
                .thenReturn("BPM engine not available");
        when(messages.getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineNotAvailable.defaultDescription"))
                .thenReturn("Unable to connect to the BPM engine. Please try again later.");

        // when
        handler.handle(new EngineConnectionFailedException("Connection refused", -1, "Connection refused"));

        // then
        verify(messages).getMessage(EngineConnectionFailedExceptionHandler.class, "exceptionDialog.engineNotAvailable.header");
        verify(notifications).create("BPM engine not available", "Unable to connect to the BPM engine. Please try again later.");
    }
}
