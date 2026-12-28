package io.flowset.control.util;

import feign.FeignException;
import io.flowset.control.exception.EngineConnectionFailedException;
import io.flowset.control.exception.EngineRequestTimeoutException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

public class ExceptionUtils {

    /**
     * Determines whether the specified exception is related to a connection error.
     *
     * @param exception the exception to be checked for a connection error.
     * @return true if the exception represents a connection error, otherwise - false.
     */
    public static boolean isConnectionError(Throwable exception) {
        return exception instanceof ConnectException || exception instanceof SocketTimeoutException;
    }

    /**
     * Determines whether the specified exception is related to a request timeout.
     * A timeout means that the engine is reachable, but it does not answer within the configured read timeout.
     *
     * @param exception the exception to be checked for a request timeout.
     * @return true if the exception represents a request timeout, otherwise - false.
     */
    public static boolean isTimeoutError(Throwable exception) {
        return exception instanceof SocketTimeoutException;
    }

    /**
     * Creates an exception for a failed request to the BPM engine.
     * Returns {@link EngineRequestTimeoutException} when the root cause is a timeout, otherwise
     * {@link EngineConnectionFailedException}.
     *
     * @param exception the exception thrown by the request.
     * @param rootCause the root cause of the exception.
     * @return an exception describing the failed request.
     */
    public static EngineConnectionFailedException createConnectionFailedException(Throwable exception, Throwable rootCause) {
        return createConnectionFailedException(exception, rootCause, -1);
    }

    /**
     * Creates an exception for a failed request to the BPM engine with the given status code.
     * Returns {@link EngineRequestTimeoutException} when the root cause is a timeout, otherwise
     * {@link EngineConnectionFailedException}.
     *
     * @param exception the exception thrown by the request.
     * @param rootCause the root cause of the exception.
     * @param statusCode the response status code, or -1 if there is no response.
     * @return an exception describing the failed request.
     */
    public static EngineConnectionFailedException createConnectionFailedException(Throwable exception, Throwable rootCause, int statusCode) {
        String message = exception != null ? exception.getMessage() : null;
        if (isTimeoutError(rootCause)) {
            return new EngineRequestTimeoutException(message, statusCode, message);
        }
        return new EngineConnectionFailedException(message, statusCode, message);
    }

    /**
     * Determines whether the specified exception represents a 404 error.
     *
     * @param exception the exception to be checked for a 404 error.
     * @return true if the exception represents a 404 error, otherwise - false.
     */
    public static boolean isNotFoundError(Throwable exception) {
        return exception instanceof FeignException feignException && feignException.status() == 404;
    }
}
