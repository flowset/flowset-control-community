/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.core.metamodel.annotation.DatatypeDef;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The default datatype of {@link EngineDateTime}: every entity attribute of this type gets it without an
 * annotation.
 * <p>
 * A date is presented by the clock of Flowset Control: it is corrected by the difference between the clocks of the
 * engine and Flowset Control, see {@link EngineDateTimeConverter}. It suits dates the user acts on, e.g. a due
 * date or a filter by the start time: "in 5 minutes" by the clock of the user is in 5 minutes for the engine.
 *
 * @see RawEngineDateTimeDatatype
 */
@DatatypeDef(id = EngineDateTimeDatatype.DATATYPE_NAME, javaClass = EngineDateTime.class, defaultForClass = true,
        value = "control_EngineDateTimeDatatype")
public class EngineDateTimeDatatype extends AbstractEngineDateTimeDatatype {

    public static final String DATATYPE_NAME = "engineDateTime";

    @Override
    public @Nullable OffsetDateTime toUserDateTime(@Nullable EngineDateTime value, @Nullable UUID engineId) {
        EngineDateTimeConverter converter = engineDateTimeConverterProvider.getObject();
        return engineId != null ? converter.toUserDateTime(value, engineId) : converter.toUserDateTime(value);
    }

    @Override
    public @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime userDateTime) {
        return engineDateTimeConverterProvider.getObject().toEngineDateTime(userDateTime);
    }
}