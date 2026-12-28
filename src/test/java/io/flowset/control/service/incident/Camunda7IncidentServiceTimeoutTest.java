/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.incident;

import io.flowset.control.exception.EngineConnectionFailedException;
import io.flowset.control.mapper.IncidentMapper;
import io.flowset.control.service.engine.EngineTenantProvider;
import io.flowset.control.service.incident.impl.Camunda7IncidentServiceImpl;
import io.jmix.core.Messages;
import org.camunda.community.rest.client.api.HistoryApiClient;
import org.camunda.community.rest.client.api.IncidentApiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("Engine request timeout handling in incident loading")
class Camunda7IncidentServiceTimeoutTest {

    private static final String READ_TIMEOUT_MESSAGE =
            "Read timed out executing GET http://localhost:8080/engine-rest/incident";

    @Test
    @DisplayName("A read timeout is reported as a request timeout, not as an unavailable engine")
    void givenReadTimeout_whenFindRuntimeIncidents_thenRequestTimeoutExceptionThrown() {
        // given
        RuntimeException failure = new RuntimeException(READ_TIMEOUT_MESSAGE, new SocketTimeoutException("Read timed out"));
        Camunda7IncidentServiceImpl incidentService = createService(failure);
        IncidentLoadContext loadContext = new IncidentLoadContext();

        // when and then
        assertThatThrownBy(() -> incidentService.findRuntimeIncidents(loadContext))
                .isInstanceOf(EngineConnectionFailedException.class)
                .hasMessage(READ_TIMEOUT_MESSAGE)
                .satisfies(exception -> assertThat(exception.getClass().getSimpleName())
                        .isEqualTo("EngineRequestTimeoutException"));
    }

    @Test
    @DisplayName("An unreachable engine is still reported as an unavailable engine")
    void givenConnectionRefused_whenFindRuntimeIncidents_thenConnectionFailedExceptionThrown() {
        // given
        RuntimeException failure = new RuntimeException("Connection refused executing GET http://localhost:8080/engine-rest/incident",
                new ConnectException("Connection refused"));
        Camunda7IncidentServiceImpl incidentService = createService(failure);
        IncidentLoadContext loadContext = new IncidentLoadContext();

        // when and then
        assertThatThrownBy(() -> incidentService.findRuntimeIncidents(loadContext))
                .isInstanceOf(EngineConnectionFailedException.class)
                .hasMessage("Connection refused executing GET http://localhost:8080/engine-rest/incident")
                .satisfies(exception -> assertThat(exception.getClass().getSimpleName())
                        .isEqualTo("EngineConnectionFailedException"));
    }

    private static Camunda7IncidentServiceImpl createService(RuntimeException failure) {
        IncidentApiClient incidentApiClient = mock(IncidentApiClient.class, invocation -> {
            throw failure;
        });
        return new Camunda7IncidentServiceImpl(incidentApiClient,
                mock(HistoryApiClient.class),
                mock(IncidentMapper.class),
                mock(Messages.class),
                mock(EngineTenantProvider.class));
    }
}
