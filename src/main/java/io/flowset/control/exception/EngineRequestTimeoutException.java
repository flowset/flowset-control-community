/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.exception;

/**
 * An exception occurs when a request to the BPM engine fails because the engine does not respond
 * within the configured read timeout. The engine is reachable, but the response takes longer than allowed.
 * <p>
 * It is a special case of {@link EngineConnectionFailedException} so existing error handling keeps working.
 */
public class EngineRequestTimeoutException extends EngineConnectionFailedException {

    public EngineRequestTimeoutException(int statusCode, String responseErrorMessage) {
        super(statusCode, responseErrorMessage);
    }

    public EngineRequestTimeoutException(String message, int statusCode, String responseErrorMessage) {
        super(message, statusCode, responseErrorMessage);
    }

    public EngineRequestTimeoutException(String message, Throwable cause, int statusCode, String responseErrorMessage) {
        super(message, cause, statusCode, responseErrorMessage);
    }
}
