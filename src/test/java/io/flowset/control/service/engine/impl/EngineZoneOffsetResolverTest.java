/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.entity.engine.EngineType;
import io.flowset.control.property.EngineConnectionCheckProperties;
import io.flowset.control.property.EngineProperties;
import io.flowset.control.restsupport.FeignClientProvider;
import io.flowset.control.service.engine.EngineOperationServiceProvider;
import io.flowset.control.service.engine.EngineService;
import io.flowset.control.service.engine.ZoneOffsetSource;
import io.flowset.control.service.engine.auth.EngineAuthenticator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EngineZoneOffsetResolverTest {

    private static final String DEPLOYMENTS_PATH = "/deployment?sortBy=deploymentTime&sortOrder=desc&maxResults=1";
    private static final String HISTORY_PATH = "/history/process-instance?sortBy=startTime&sortOrder=desc&maxResults=1";

    private final UUID engineId = UUID.randomUUID();
    private final Map<String, String> responses = new HashMap<>();
    private final Set<String> failingPaths = new HashSet<>();
    private final AtomicInteger requestCount = new AtomicInteger();

    private EngineService engineService;
    private EngineTimeResolver engineTimeResolver;
    private TestEngineZoneOffsetResolver resolver;

    @BeforeEach
    void setUp() {
        BpmEngine engine = mock(BpmEngine.class);
        when(engine.getBaseUrl()).thenReturn("http://localhost:8080/engine-rest");
        when(engine.getType()).thenReturn(EngineType.CAMUNDA_7);

        engineService = mock(EngineService.class);
        when(engineService.findEngineByUuid(engineId)).thenReturn(engine);

        EngineProperties engineProperties = new EngineProperties(null, "Camunda", null, 10_000L, 3_600_000L, 300_000L, 2_000L);
        EngineConnectionCheckProperties checkProperties = new EngineConnectionCheckProperties(30, 1000, 1000, 1, 100);

        EngineOperationServiceProvider engineOperationServiceProvider = mock(EngineOperationServiceProvider.class);
        when(engineOperationServiceProvider.getConnectionProvider(EngineType.CAMUNDA_7))
                .thenReturn(new Camunda7EngineConnectionProvider(mock(FeignClientProvider.class), checkProperties,
                        mock(EngineAuthenticator.class), mock(EngineTimeResolver.class)));
        when(engineOperationServiceProvider.getConnectionProvider(null))
                .thenReturn(new NoopEngineConnectionProvider());

        engineTimeResolver = mock(EngineTimeResolver.class);

        resolver = new TestEngineZoneOffsetResolver(engineService, mock(EngineAuthenticator.class),
                engineProperties, checkProperties, engineOperationServiceProvider, engineTimeResolver);
    }

    @Test
    void givenDeployment_whenGetZoneOffset_thenOffsetOfDeploymentTimeReturned() {
        responses.put(DEPLOYMENTS_PATH, "[{\"id\":\"1\",\"deploymentTime\":\"2026-10-06T16:40:13.533+0300\"}]");

        assertThat(resolver.getZoneOffset(engineId)).contains(ZoneOffset.ofHours(3));
    }

    @Test
    void givenNoDeployments_whenGetZoneOffset_thenOffsetOfHistoricInstanceReturned() {
        responses.put(DEPLOYMENTS_PATH, "[]");
        responses.put(HISTORY_PATH, "[{\"id\":\"2\",\"startTime\":\"2026-10-06T16:40:13.533+1000\"}]");

        assertThat(resolver.getZoneOffset(engineId)).contains(ZoneOffset.ofHours(10));
    }

    @Test
    void givenNoData_whenGetZoneOffset_thenEmpty() {
        responses.put(DEPLOYMENTS_PATH, "[]");
        responses.put(HISTORY_PATH, "[]");

        assertThat(resolver.getZoneOffset(engineId)).isEmpty();
    }

    @Test
    void givenExpiredOffset_whenGetZoneOffset_thenOffsetResolvedAgain() {
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        resolver.records.put(engineId, new EngineZoneOffsetResolver.OffsetRecord(ZoneOffset.ofHours(3), 0L, 1L));

        assertThat(resolver.getZoneOffset(engineId)).contains(ZoneOffset.ofHours(4));
        assertThat(requestCount.get()).isEqualTo(1);
    }

    @Test
    void givenUnknownOffset_whenGetZoneOffsetAgain_thenEngineNotRequestedWhileUnknownOffsetIsActual() {
        responses.put(DEPLOYMENTS_PATH, "[]");
        responses.put(HISTORY_PATH, "[]");
        resolver.getZoneOffset(engineId);

        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");

        assertThat(resolver.getZoneOffset(engineId)).isEmpty();
        assertThat(requestCount.get()).isEqualTo(2);
    }

    @Test
    void givenUnknownOffset_whenGetZoneOffset_thenCachedForLifetimeOfUnknownZoneOffset() {
        responses.put(DEPLOYMENTS_PATH, "[]");
        responses.put(HISTORY_PATH, "[]");

        resolver.getZoneOffset(engineId);

        assertThat(resolver.records.get(engineId))
                .isInstanceOf(EngineZoneOffsetResolver.UnknownOffsetRecord.class)
                .extracting(EngineZoneOffsetResolver.ZoneOffsetRecord::lifetimeInMillis)
                .isEqualTo(300_000L);
    }

    @Test
    void givenExpiredUnknownOffset_whenGetZoneOffset_thenOffsetResolvedAndCachedForLifetimeOfZoneOffset() {
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        resolver.records.put(engineId, new EngineZoneOffsetResolver.UnknownOffsetRecord(0L, 1L));

        assertThat(resolver.getZoneOffset(engineId)).contains(ZoneOffset.ofHours(4));
        assertThat(resolver.records.get(engineId).lifetimeInMillis()).isEqualTo(3_600_000L);
    }

    @Test
    @DisplayName("Other sources are not requested when the engine does not respond")
    void givenEngineNotResponding_whenGetZoneOffset_thenOtherSourcesNotRequested() {
        //given
        failingPaths.add(DEPLOYMENTS_PATH);
        responses.put(HISTORY_PATH, "[{\"startTime\":\"2026-10-06T16:40:13.533+1000\"}]");

        //when
        Optional<ZoneOffset> offset = resolver.getZoneOffset(engineId);

        //then
        assertThat(offset).isEmpty();
        assertThat(requestCount.get()).isEqualTo(1);
        assertThat(resolver.records.get(engineId)).isInstanceOf(EngineZoneOffsetResolver.UnknownOffsetRecord.class);
    }

    @Test
    @DisplayName("Engine with unavailable time is not requested and nothing is cached")
    void givenEngineWithUnavailableTime_whenGetZoneOffset_thenEngineNotRequested() {
        //given
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        when(engineTimeResolver.isUnavailable(engineId)).thenReturn(true);

        //when
        Optional<ZoneOffset> offset = resolver.getZoneOffset(engineId);

        //then
        assertThat(offset).isEmpty();
        assertThat(requestCount.get()).isZero();
        assertThat(resolver.records).doesNotContainKey(engineId);
    }

    @Test
    @DisplayName("Actual cached offset is returned even if the engine time is unavailable")
    void givenCachedOffsetAndEngineWithUnavailableTime_whenGetZoneOffset_thenCachedOffsetReturned() {
        //given
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        resolver.getZoneOffset(engineId);
        when(engineTimeResolver.isUnavailable(engineId)).thenReturn(true);

        //when
        Optional<ZoneOffset> offset = resolver.getZoneOffset(engineId);

        //then
        assertThat(offset).contains(ZoneOffset.ofHours(4));
        assertThat(requestCount.get()).isEqualTo(1);
    }

    @Test
    void givenResolvedOffset_whenGetZoneOffsetAgain_thenCachedValueUsed() {
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");

        resolver.getZoneOffset(engineId);
        resolver.getZoneOffset(engineId);

        assertThat(requestCount.get()).isEqualTo(1);
    }

    @Test
    void givenCachedOffset_whenInvalidate_thenOffsetResolvedAgain() {
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        resolver.getZoneOffset(engineId);

        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0200\"}]");
        resolver.invalidate(engineId);

        assertThat(resolver.getZoneOffset(engineId)).contains(ZoneOffset.ofHours(2));
        assertThat(requestCount.get()).isEqualTo(2);
    }

    @Test
    void givenUnknownEngine_whenGetZoneOffset_thenEmpty() {
        assertThat(resolver.getZoneOffset(UUID.randomUUID())).isEmpty();
        assertThat(requestCount.get()).isZero();
    }

    @Test
    void givenEngineOfUnknownType_whenGetZoneOffset_thenEmpty() {
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        UUID unknownTypeEngineId = UUID.randomUUID();
        when(engineService.findEngineByUuid(unknownTypeEngineId)).thenReturn(mock(BpmEngine.class));

        assertThat(resolver.getZoneOffset(unknownTypeEngineId)).isEmpty();
        assertThat(requestCount.get()).isZero();
        assertThat(resolver.isStoredUnsupported(unknownTypeEngineId)).isTrue();
    }

    @Test
    @DisplayName("Engine of a type without offset sources is not loaded again until it is invalidated")
    void givenUnsupportedEngine_whenGetZoneOffsetAgain_thenEngineNotLoadedUntilInvalidated() {
        //given
        UUID unknownTypeEngineId = UUID.randomUUID();
        BpmEngine unknownTypeEngine = mock(BpmEngine.class);
        when(engineService.findEngineByUuid(unknownTypeEngineId)).thenReturn(unknownTypeEngine);
        resolver.getZoneOffset(unknownTypeEngineId);

        //when
        resolver.getZoneOffset(unknownTypeEngineId);

        //then
        verify(engineService, times(1)).findEngineByUuid(unknownTypeEngineId);

        //when the type of the engine is changed
        when(unknownTypeEngine.getType()).thenReturn(EngineType.CAMUNDA_7);
        when(unknownTypeEngine.getBaseUrl()).thenReturn("http://localhost:8080/engine-rest");
        responses.put(DEPLOYMENTS_PATH, "[{\"deploymentTime\":\"2026-10-06T16:40:13.533+0400\"}]");
        resolver.invalidate(unknownTypeEngineId);

        //then
        assertThat(resolver.getZoneOffset(unknownTypeEngineId)).contains(ZoneOffset.ofHours(4));
        assertThat(resolver.isStoredUnsupported(unknownTypeEngineId)).isFalse();
    }

    @Test
    @DisplayName("Engine with offset sources is not stored as unsupported, whether the offset is known or not")
    void givenEngineWithSources_whenIsStoredUnsupported_thenFalse() {
        //given
        responses.put(DEPLOYMENTS_PATH, "[]");
        responses.put(HISTORY_PATH, "[]");

        //when
        resolver.getZoneOffset(engineId);

        //then
        assertThat(resolver.isStoredUnsupported(engineId)).isFalse();
    }

    @Test
    @DisplayName("Offset of ISO date")
    void givenIsoDateSource_whenExtractOffset_thenOffsetReturned() {
        //given
        ZoneOffsetSource source = new ZoneOffsetSource()
                .setDateField("deploymentTime")
                .setDateFormatter(DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        //when
        ZoneOffset offset = resolver.extractOffset("[{\"deploymentTime\":\"2026-10-06T16:40:13.533+04:00\"}]", source);

        //then
        assertThat(offset).isEqualTo(ZoneOffset.ofHours(4));
    }

    @Test
    @DisplayName("Offset of ISO date in UTC")
    void givenIsoUtcDateSource_whenExtractOffset_thenUtcReturned() {
        //given
        ZoneOffsetSource source = new ZoneOffsetSource()
                .setDateField("deploymentTime")
                .setDateFormatter(DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        //when
        ZoneOffset offset = resolver.extractOffset("[{\"deploymentTime\":\"2026-10-06T16:40:13.533Z\"}]", source);

        //then
        assertThat(offset).isEqualTo(ZoneOffset.UTC);
    }

    private class TestEngineZoneOffsetResolver extends EngineZoneOffsetResolver {

        TestEngineZoneOffsetResolver(EngineService engineService, EngineAuthenticator engineAuthenticator,
                                     EngineProperties engineProperties,
                                     EngineConnectionCheckProperties connectionCheckProperties,
                                     EngineOperationServiceProvider engineOperationServiceProvider,
                                     EngineTimeResolver engineTimeResolver) {
            super(engineService, engineAuthenticator, engineProperties, connectionCheckProperties,
                    engineOperationServiceProvider, engineTimeResolver);
        }

        @Override
        protected String requestEngine(BpmEngine engine, String path) {
            requestCount.incrementAndGet();
            if (failingPaths.contains(path)) {
                throw new ResourceAccessException("Connection refused", new IOException("Connection refused"));
            }
            return responses.get(path);
        }
    }
}
