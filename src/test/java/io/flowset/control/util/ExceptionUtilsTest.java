/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.util;

import io.flowset.control.exception.EngineConnectionFailedException;
import io.flowset.control.exception.EngineRequestTimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Classification of BPM engine request errors in ExceptionUtils")
class ExceptionUtilsTest {

    @Test
    @DisplayName("Read timeout is classified as a request timeout, not as an unavailable engine")
    void givenReadTimeout_whenCreateConnectionFailedException_thenRequestTimeoutExceptionReturned() {
        // given
        RuntimeException exception = new RuntimeException("Read timed out executing GET http://localhost:8080/engine-rest/history/process-instance");
        Throwable rootCause = new SocketTimeoutException("Read timed out");

        // when
        EngineConnectionFailedException result = ExceptionUtils.createConnectionFailedException(exception, rootCause);

        // then
        assertThat(result).isInstanceOf(EngineRequestTimeoutException.class);
        assertThat(result.getMessage()).isEqualTo(exception.getMessage());
        assertThat(result.getStatusCode()).isEqualTo(-1);
        assertThat(result.getResponseErrorMessage()).isEqualTo(exception.getMessage());
    }

    @Test
    @DisplayName("Unreachable engine stays a connection error")
    void givenConnectException_whenCreateConnectionFailedException_thenConnectionFailedExceptionReturned() {
        // given
        RuntimeException exception = new RuntimeException("Connection refused executing GET http://localhost:8080/engine-rest/history/process-instance");
        Throwable rootCause = new ConnectException("Connection refused");

        // when
        EngineConnectionFailedException result = ExceptionUtils.createConnectionFailedException(exception, rootCause);

        // then
        assertThat(result).isInstanceOf(EngineConnectionFailedException.class);
        assertThat(result).isNotInstanceOf(EngineRequestTimeoutException.class);
        assertThat(result.getMessage()).isEqualTo(exception.getMessage());
        assertThat(result.getStatusCode()).isEqualTo(-1);
    }

    @Test
    @DisplayName("Status code is kept when a timeout is converted to an exception")
    void givenTimeout_whenCreateConnectionFailedExceptionWithStatusCode_thenStatusCodeKept() {
        // given
        RuntimeException exception = new RuntimeException("Read timed out executing POST http://localhost:8080/engine-rest/deployment/create");
        Throwable rootCause = new SocketTimeoutException("Read timed out");

        // when
        EngineConnectionFailedException result = ExceptionUtils.createConnectionFailedException(exception, rootCause, 1);

        // then
        assertThat(result).isInstanceOf(EngineRequestTimeoutException.class);
        assertThat(result.getStatusCode()).isEqualTo(1);
    }

    @Test
    @DisplayName("Only SocketTimeoutException is a timeout error")
    void givenTimeoutAndConnectionExceptions_whenIsTimeoutError_thenOnlyTimeoutIsTrue() {
        assertThat(ExceptionUtils.isTimeoutError(new SocketTimeoutException("Read timed out"))).isTrue();
        assertThat(ExceptionUtils.isTimeoutError(new ConnectException("Connection refused"))).isFalse();
        assertThat(ExceptionUtils.isTimeoutError(new IllegalStateException("Other error"))).isFalse();
    }

    @Test
    @DisplayName("SocketTimeoutException is still a connection error for existing error handling")
    void givenTimeoutAndConnectionExceptions_whenIsConnectionError_thenBothAreTrue() {
        assertThat(ExceptionUtils.isConnectionError(new SocketTimeoutException("Read timed out"))).isTrue();
        assertThat(ExceptionUtils.isConnectionError(new ConnectException("Connection refused"))).isTrue();
        assertThat(ExceptionUtils.isConnectionError(new IllegalStateException("Other error"))).isFalse();
    }
}
