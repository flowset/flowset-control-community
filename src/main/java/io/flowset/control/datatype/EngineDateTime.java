/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import org.jspecify.annotations.Nullable;

import java.io.Serializable;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Date;

/**
 * A moment of time by the clock of a BPM engine: a date received from the engine or a date to send to it.
 * <p>
 * The clock of an engine can differ from the clock of Flowset Control, so a date of the engine is not the date to
 * show to the user, and a date entered by the user is not the date to send to the engine. The separate type makes
 * the difference explicit: the only way to get one from the other is {@link EngineDateTimeConverter}, so the
 * correction can be neither forgotten nor applied twice.
 * <p>
 * The value does not keep the difference between the clocks: it is measured again on every request to the engine
 * and is applied by the converter at the moment of the conversion.
 * <p>
 * Two values are equal if they denote the same moment, whatever their zone offsets are.
 * <p>
 * In JSON the value is written as the date by the clock of the engine.
 */
public final class EngineDateTime implements Comparable<EngineDateTime>, Serializable {

    private final OffsetDateTime value;

    private EngineDateTime(OffsetDateTime value) {
        this.value = value;
    }

    /**
     * @param value the date by the clock of the engine: as received from the engine or as it is to be sent to it
     * @return the engine date, {@code null} if {@code value} is {@code null}
     */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static @Nullable EngineDateTime of(@Nullable OffsetDateTime value) {
        return value == null ? null : new EngineDateTime(value);
    }

    /**
     * @param value the date by the clock of the engine: as received from the engine or as it is to be sent to it
     * @return the engine date, {@code null} if {@code value} is {@code null}
     */
    public static @Nullable EngineDateTime of(@Nullable Date value) {
        return value == null ? null : new EngineDateTime(value.toInstant().atOffset(ZoneOffset.UTC));
    }

    /**
     * @param value the engine date, {@code null} if there is no date
     * @return the date by the clock of the engine, to send to the engine or to compare with other dates of the
     * engine; {@code null} if there is no date
     */
    public static @Nullable OffsetDateTime unwrap(@Nullable EngineDateTime value) {
        return value == null ? null : value.value;
    }

    /**
     * @return the date by the clock of the engine, to send to the engine. To show the date to the user, convert it
     * with {@link EngineDateTimeConverter#toUserDateTime(EngineDateTime)} instead
     */
    @JsonValue
    public OffsetDateTime toOffsetDateTime() {
        return value;
    }

    /**
     * @return the moment by the clock of the engine
     */
    public Instant toInstant() {
        return value.toInstant();
    }

    /**
     * @return the date by the clock of the engine, to send to the engine
     */
    public Date toDate() {
        return Date.from(value.toInstant());
    }

    /**
     * @param other another date of the same engine
     * @return {@code true} if this moment is later than the other one
     */
    public boolean isAfter(EngineDateTime other) {
        return compareTo(other) > 0;
    }

    /**
     * @param other another date of the same engine
     * @return {@code true} if this moment is earlier than the other one
     */
    public boolean isBefore(EngineDateTime other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(EngineDateTime other) {
        return toInstant().compareTo(other.toInstant());
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof EngineDateTime other && toInstant().equals(other.toInstant());
    }

    @Override
    public int hashCode() {
        return toInstant().hashCode();
    }

    /**
     * @return the date by the clock of the engine in the ISO-8601 format
     */
    @Override
    public String toString() {
        return value.toString();
    }
}
