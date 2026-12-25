/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineConnectionCheckProperties;
import io.flowset.control.property.EngineProperties;
import io.flowset.control.restsupport.FeignClientProvider;
import io.flowset.control.security.UserTimeZoneResolver;
import io.flowset.control.service.engine.EngineConnectionProvider;
import io.flowset.control.service.engine.EngineOperationServiceProvider;
import io.flowset.control.service.engine.EngineService;
import io.flowset.control.service.engine.EngineTimeResult;
import io.flowset.control.service.engine.EngineTimeSource;
import io.flowset.control.service.engine.auth.EngineAuthenticator;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;

import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@Tag("integrationTest")
@DisplayName("Request of engine time by its source")
class EngineTimeRequestorTest {

    private static final UUID ENGINE_ID = UUID.fromString("0f1c2a3b-0000-4000-8000-000000000001");
    private static final String VERSION_URL = "http://engine:8080/engine-rest/version";

    private BpmEngine engine;
    private EngineAuthenticator engineAuthenticator;
    private EngineConnectionCheckProperties checkProperties;
    private EngineConnectionProvider connectionProvider;
    private EngineTimeServiceImpl service;
    private EngineTimeResolver resolver;
    private EngineService engineService;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        engine = mock(BpmEngine.class);
        when(engine.getId()).thenReturn(ENGINE_ID);
        when(engine.getBaseUrl()).thenReturn("http://engine:8080/engine-rest");

        engineAuthenticator = mock(EngineAuthenticator.class);
        doAnswer(invocation -> {
            invocation.<HttpHeaders>getArgument(1).setBearerAuth("token");
            return null;
        }).when(engineAuthenticator).applyAuthentication(eq(engine), any(HttpHeaders.class));

        checkProperties = mock(EngineConnectionCheckProperties.class);
        when(checkProperties.getConnectTimeout()).thenReturn(1_000);
        when(checkProperties.getReadTimeout()).thenReturn(1_000);

        connectionProvider = mock(EngineConnectionProvider.class);
        when(connectionProvider.getTimeSource(engine)).thenReturn(new EngineTimeSource().setPath("/version"));
        EngineOperationServiceProvider operationServiceProvider = mock(EngineOperationServiceProvider.class);
        when(operationServiceProvider.getConnectionProvider(any())).thenReturn(connectionProvider);

        engineService = mock(EngineService.class);
        when(engineService.findEngineByUuid(ENGINE_ID)).thenReturn(engine);
        EngineProperties engineProperties = mock(EngineProperties.class);
        when(engineProperties.getOffsetLifetimeInMillis()).thenReturn(10_000L);

        resolver = new EngineTimeResolver(engineService, engineProperties);
        EngineTimeRequestor requestor = new EngineTimeRequestor(operationServiceProvider, engineAuthenticator,
                resolver, checkProperties);
        Messages messages = mock(Messages.class);
        when(messages.getMessage(anyString(), any(java.util.Locale.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        UserTimeZoneResolver userTimeZoneResolver = mock(UserTimeZoneResolver.class);
        when(userTimeZoneResolver.getTimeZone()).thenReturn(TimeZone.getTimeZone("UTC"));

        service = new EngineTimeServiceImpl(requestor, resolver, mock(CurrentAuthentication.class),
                messages, userTimeZoneResolver, mock(EngineZoneOffsetResolver.class));
        server = MockRestServiceServer.bindTo(requestor.restTemplate).build();
    }

    @Test
    @DisplayName("Camunda 7 time source is the request for the engine version")
    void givenCamunda7Engine_whenGetTimeSource_thenVersionPathReturned() {
        // given
        Camunda7EngineConnectionProvider provider = new Camunda7EngineConnectionProvider(
                mock(FeignClientProvider.class), checkProperties, engineAuthenticator, mock(EngineTimeResolver.class));

        // when
        EngineTimeSource source = provider.getTimeSource(engine);

        // then
        assertThat(source.getPath()).isEqualTo("/version");
    }

    @Test
    @DisplayName("Engine without a known type has no time source")
    void givenUnknownEngineType_whenGetTimeSource_thenNullReturned() {
        // given, when, then
        assertThat(new NoopEngineConnectionProvider().getTimeSource(engine)).isNull();
    }

    @Test
    @DisplayName("Engine time is obtained by exactly one authenticated request of the time source")
    void givenTimeSource_whenGetEngineOffset_thenOneAuthenticatedRequestMade() {
        // given
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .andRespond(withSuccess("{\"version\":\"7.22.0\"}", MediaType.APPLICATION_JSON)
                        .headers(dateHeader(System.currentTimeMillis() + 60_000L)));

        // when
        Long offset = service.getEngineOffsetInMillis(ENGINE_ID);

        // then
        server.verify();
        verify(engineAuthenticator, times(1)).applyAuthentication(eq(engine), any(HttpHeaders.class));
        assertThat(offset).isBetween(58_000L, 62_000L);
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
    }

    @Test
    @DisplayName("Engine is not requested again while its time is actual")
    void givenActualEngineTime_whenGetEngineOffsetAgain_thenEngineNotRequested() {
        // given
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andRespond(withSuccess().headers(dateHeader(System.currentTimeMillis())));
        Long firstOffset = service.getEngineOffsetInMillis(ENGINE_ID);

        // when
        Long secondOffset = service.getEngineOffsetInMillis(ENGINE_ID);

        // then
        server.verify();
        assertThat(secondOffset).isEqualTo(firstOffset);
    }

    @Test
    @DisplayName("Request is not retried and the engine time becomes unavailable when the engine responds with an error")
    void givenEngineError_whenGetEngineOffset_thenOneRequestMadeAndTimeUnavailable() {
        // given
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        // when
        Long offset = service.getEngineOffsetInMillis(ENGINE_ID);
        Long offsetWhileErrorIsActual = service.getEngineOffsetInMillis(ENGINE_ID);

        // then
        server.verify();
        assertThat(offset).isNull();
        assertThat(offsetWhileErrorIsActual).isNull();
        assertThat(resolver.isUnavailable(ENGINE_ID)).isTrue();
    }

    @Test
    @DisplayName("Engine without a time source is not supported: it is not requested and not checked again")
    void givenNoTimeSource_whenGetEngineOffset_thenNotSupportedAndEngineNotRequested() {
        // given
        when(connectionProvider.getTimeSource(engine)).thenReturn(null);

        // when
        Long offset = service.getEngineOffsetInMillis(ENGINE_ID);
        Long offsetAgain = service.getEngineOffsetInMillis(ENGINE_ID);
        Long time = service.getEngineTimeInMillis(ENGINE_ID);

        // then
        server.verify();
        assertThat(offset).isNull();
        assertThat(offsetAgain).isNull();
        assertThat(time).isNull();
        assertThat(resolver.isStoredUnsupported(ENGINE_ID)).isTrue();
        assertThat(resolver.isUnavailable(ENGINE_ID)).isFalse();
        verify(connectionProvider, times(1)).getTimeSource(engine);
        verify(engineService, times(1)).findEngineByUuid(ENGINE_ID);
    }

    @Test
    @DisplayName("Engine is asked for its time again when it gets a time source after its settings are changed")
    void givenNotSupportedEngine_whenInvalidatedAndSourceAppears_thenEngineRequested() {
        // given
        when(connectionProvider.getTimeSource(engine)).thenReturn(null);
        service.getEngineOffsetInMillis(ENGINE_ID);
        when(connectionProvider.getTimeSource(engine)).thenReturn(new EngineTimeSource().setPath("/version"));
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andRespond(withSuccess().headers(dateHeader(System.currentTimeMillis())));

        // when
        service.invalidate(ENGINE_ID);
        Long offset = service.getEngineOffsetInMillis(ENGINE_ID);

        // then
        server.verify();
        assertThat(offset).isNotNull();
        assertThat(resolver.isStoredUnsupported(ENGINE_ID)).isFalse();
    }

    @Test
    @DisplayName("Time view is the formatted time when the engine responds")
    void givenRespondingEngine_whenGetEngineTimeView_thenAvailable() {
        // given
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andRespond(withSuccess().headers(dateHeader(System.currentTimeMillis())));

        // when
        EngineTimeResult result = service.getEngineTimeView(ENGINE_ID);

        // then
        assertThat(result).isInstanceOfSatisfying(EngineTimeResult.Available.class, available -> {
            assertThat(available.time().userTime()).endsWith("UTC+00:00");
            assertThat(available.time().serverTime()).isEqualTo(available.time().userTime());
        });
    }

    @Test
    @DisplayName("Time view tells that the engine time is unavailable when the engine responds with an error")
    void givenEngineError_whenGetEngineTimeView_thenUnavailable() {
        // given
        server.expect(ExpectedCount.once(), requestTo(VERSION_URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        // when
        EngineTimeResult result = service.getEngineTimeView(ENGINE_ID);

        // then
        assertThat(result).isInstanceOf(EngineTimeResult.Unavailable.class);
    }

    @Test
    @DisplayName("Time view tells that the engine time is not supported when the engine has no time source")
    void givenNoTimeSource_whenGetEngineTimeView_thenNotSupported() {
        // given
        when(connectionProvider.getTimeSource(engine)).thenReturn(null);

        // when
        EngineTimeResult result = service.getEngineTimeView(ENGINE_ID);

        // then
        server.verify();
        assertThat(result).isInstanceOf(EngineTimeResult.NotSupported.class);
    }

    @Test
    @DisplayName("Time view tells nothing about the reason when the engine does not exist")
    void givenMissingEngine_whenGetEngineTimeView_thenUnknown() {
        assertThat(service.getEngineTimeView(UUID.randomUUID())).isInstanceOf(EngineTimeResult.Unknown.class);
    }

    private static HttpHeaders dateHeader(long date) {
        HttpHeaders headers = new HttpHeaders();
        headers.setDate(date);
        return headers;
    }
}
