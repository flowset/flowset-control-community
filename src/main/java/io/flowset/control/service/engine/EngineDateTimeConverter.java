/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine;

import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineProperties;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * The only place where dates are converted between the clock of a BPM engine ({@link EngineDateTime}) and the
 * clock of Flowset Control, by which dates are shown to the user and entered by them.
 * <p>
 * The difference between the clocks is the one measured by {@link EngineTimeService}. If it is unknown, e.g. no
 * engine is selected or the engine has not responded yet, or is smaller than the configured threshold, dates are
 * converted as is.
 */
@Component("control_EngineDateTimeConverter")
public class EngineDateTimeConverter {

    protected final ObjectProvider<EngineService> engineServiceProvider;
    protected final ObjectProvider<EngineTimeService> engineTimeServiceProvider;
    protected final EngineProperties engineProperties;

    public EngineDateTimeConverter(ObjectProvider<EngineService> engineServiceProvider,
                                   ObjectProvider<EngineTimeService> engineTimeServiceProvider,
                                   EngineProperties engineProperties) {
        this.engineServiceProvider = engineServiceProvider;
        this.engineTimeServiceProvider = engineTimeServiceProvider;
        this.engineProperties = engineProperties;
    }

    /**
     * Converts a date of the selected engine to the date to show to the user.
     *
     * @param engineDateTime the date by the clock of the selected engine
     * @return the same moment by the clock of Flowset Control, {@code null} if there is no date
     */
    public @Nullable OffsetDateTime toUserDateTime(@Nullable EngineDateTime engineDateTime) {
        return toUserDateTime(engineDateTime, getSelectedEngineId());
    }

    /**
     * Converts a date of the given engine to the date to show to the user.
     *
     * @param engineDateTime the date by the clock of the engine
     * @param engineId       the identifier of the engine, {@code null} if the engine is unknown
     * @return the same moment by the clock of Flowset Control, {@code null} if there is no date
     */
    public @Nullable OffsetDateTime toUserDateTime(@Nullable EngineDateTime engineDateTime, @Nullable UUID engineId) {
        if (engineDateTime == null) {
            return null;
        }
        return engineDateTime.toOffsetDateTime().minus(getClockDifferenceInMillis(engineId), ChronoUnit.MILLIS);
    }

    /**
     * Converts a date entered by the user to the date to send to the selected engine.
     *
     * @param userDateTime the date by the clock of Flowset Control
     * @return the same moment by the clock of the selected engine, {@code null} if there is no date
     */
    public @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime userDateTime) {
        return toEngineDateTime(userDateTime, getSelectedEngineId());
    }

    /**
     * Converts a date entered by the user to the date to send to the given engine.
     *
     * @param userDateTime the date by the clock of Flowset Control
     * @param engineId     the identifier of the engine, {@code null} if the engine is unknown
     * @return the same moment by the clock of the engine, {@code null} if there is no date
     */
    public @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime userDateTime, @Nullable UUID engineId) {
        if (userDateTime == null) {
            return null;
        }
        return EngineDateTime.of(userDateTime.plus(getClockDifferenceInMillis(engineId), ChronoUnit.MILLIS));
    }

    /**
     * @return how many milliseconds the clock of the engine is ahead of the clock of Flowset Control, {@code 0} if
     * it is unknown or smaller than {@link EngineProperties#getClockDifferenceThresholdInMillis()}: the difference
     * is measured with a precision of about a second, so a small one is a measurement error, not a difference
     */
    protected long getClockDifferenceInMillis(@Nullable UUID engineId) {
        if (engineId == null) {
            return 0;
        }
        EngineTimeService engineTimeService = engineTimeServiceProvider.getIfAvailable();
        Long difference = engineTimeService != null ? engineTimeService.getEngineOffsetInMillis(engineId) : null;
        if (difference == null || Math.abs(difference) < engineProperties.getClockDifferenceThresholdInMillis()) {
            return 0;
        }
        return difference;
    }

    protected @Nullable UUID getSelectedEngineId() {
        EngineService engineService = engineServiceProvider.getIfAvailable();
        BpmEngine selectedEngine = engineService != null ? engineService.getSelectedEngine() : null;
        return selectedEngine != null ? selectedEngine.getId() : null;
    }
}
