/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.mapper;

import io.flowset.control.datatype.EngineDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Date;

/**
 * Maps dates of the engine API to {@link EngineDateTime} and back. No correction is applied: on both sides the
 * dates are by the clock of the engine.
 */
@Component("control_EngineDateTimeMapper")
public class EngineDateTimeMapper {

    public @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime value) {
        return EngineDateTime.of(value);
    }

    public @Nullable EngineDateTime toEngineDateTime(@Nullable Date value) {
        return EngineDateTime.of(value);
    }

    public @Nullable OffsetDateTime toOffsetDateTime(@Nullable EngineDateTime value) {
        return value == null ? null : value.toOffsetDateTime();
    }

    public @Nullable Date toDate(@Nullable EngineDateTime value) {
        return value == null ? null : value.toDate();
    }
}
