/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import io.jmix.core.metamodel.annotation.DatatypeDef;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The datatype of {@link EngineDateTime} that presents a date as it is stored in the engine, by the clock of the
 * engine, without the correction by the difference between the clocks.
 * <p>
 * It is for records of what happened, e.g. the user operation log of the engine: such a date is compared with the
 * database and the logs of the engine, and the difference between the clocks measured now says nothing about the
 * difference at the moment of the record.
 * <p>
 * To use it, annotate the entity attribute with {@code @PropertyDatatype(RawEngineDateTimeDatatype.DATATYPE_NAME)}.
 *
 * @see EngineDateTimeDatatype
 */
@DatatypeDef(id = RawEngineDateTimeDatatype.DATATYPE_NAME, javaClass = EngineDateTime.class,
        value = "control_RawEngineDateTimeDatatype")
public class RawEngineDateTimeDatatype extends AbstractEngineDateTimeDatatype {

    public static final String DATATYPE_NAME = "rawEngineDateTime";

    @Override
    public @Nullable OffsetDateTime toUserDateTime(@Nullable EngineDateTime value, @Nullable UUID engineId) {
        return EngineDateTime.unwrap(value);
    }

    @Override
    public @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime userDateTime) {
        return EngineDateTime.of(userDateTime);
    }
}
