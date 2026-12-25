/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine;

/**
 * The result of getting the current engine time for display: either the time or the reason why there is no time.
 */
public sealed interface EngineTimeResult {

    /**
     * The engine time is known.
     *
     * @param time engine time formatted for display
     */
    record Available(EngineTimeView time) implements EngineTimeResult {
    }

    /**
     * The time could not be obtained: the last call to the engine failed, e.g. the engine is down, or getting the
     * time ended with an error. The engine is called again later.
     */
    record Unavailable() implements EngineTimeResult {
    }

    /**
     * The time cannot be obtained at all: the type of the engine has no source of time.
     */
    record NotSupported() implements EngineTimeResult {
    }

    /**
     * There is no time for a reason that is not known, e.g. the engine no longer exists or its time is being
     * obtained right now by another request.
     */
    record Unknown() implements EngineTimeResult {
    }
}
