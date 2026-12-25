/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * A request to obtain the current time of the engine: the time is taken from the {@code Date} header of the
 * response, and the round trip time of the request is used to correct it.
 */
@Getter
@Setter
@Accessors(chain = true)
public class EngineTimeSource {
    /**
     * The request path relative to the engine base URL.
     */
    protected String path;
}
