/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.uicomponent.datetimepicker;

import io.flowset.control.datatype.AbstractEngineDateTimeDatatype;
import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.datatype.RawEngineDateTimeDatatype;
import io.flowset.control.security.UserTimeZoneResolver;
import io.jmix.core.metamodel.model.Range;
import io.jmix.flowui.component.datetimepicker.TypedDateTimePicker;
import io.jmix.flowui.data.EntityValueSource;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * A date-time field that replaces {@link TypedDateTimePicker} in the application and adds the support of
 * {@link EngineDateTime} values: the field has such a value if it has a datatype of engine dates or is bound to an
 * entity attribute of this type.
 * <p>
 * A date of an engine is shown, and a date for an engine is read, the same way data grids show the attribute: as
 * its datatype defines, i.e. by the clock of Flowset Control or, for {@link RawEngineDateTimeDatatype}, by the
 * clock of the engine; in the time zone of the field. A date entered in the field is therefore shown unchanged
 * in a data grid.
 * <p>
 * For values of the other types the field works as {@link TypedDateTimePicker}.
 *
 * @param <V> the type of the value
 */
@SuppressWarnings("rawtypes")
public class EngineDateTimePicker<V extends Comparable> extends TypedDateTimePicker<V> {

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    protected V convertToModel(@Nullable LocalDateTime presentationValue) {
        AbstractEngineDateTimeDatatype datatype = getEngineDateTimeDatatype();
        if (datatype == null) {
            return super.convertToModel(presentationValue);
        }
        if (presentationValue == null) {
            return null;
        }
        OffsetDateTime userDateTime = presentationValue.atZone(getZoneIdInternal()).toOffsetDateTime();
        return (V) datatype.toEngineDateTime(userDateTime);
    }

    @Nullable
    @Override
    protected LocalDateTime convertToPresentation(@Nullable V modelValue) {
        AbstractEngineDateTimeDatatype datatype = getEngineDateTimeDatatype();
        if (datatype == null || !(modelValue instanceof EngineDateTime engineDateTime)) {
            return super.convertToPresentation(modelValue);
        }
        OffsetDateTime userDateTime = datatype.toUserDateTime(engineDateTime, null);
        return userDateTime == null ? null : userDateTime.atZoneSameInstant(getZoneIdInternal()).toLocalDateTime();
    }

    /**
     * An engine date is shown in the time zone of the current user even if the time zone of the field is not set,
     * the same way data grids show engine dates.
     */
    @Override
    protected ZoneId getZoneIdInternal() {
        if (zoneId == null && getEngineDateTimeDatatype() != null) {
            return applicationContext.getBean(UserTimeZoneResolver.class).getTimeZone().toZoneId();
        }
        return super.getZoneIdInternal();
    }

    /**
     * @return the datatype of the engine date the field edits: the one of the bound entity attribute or the one
     * set to the field; {@code null} if the value of the field is not an engine date
     */
    protected @Nullable AbstractEngineDateTimeDatatype getEngineDateTimeDatatype() {
        if (fieldDelegate.getValueSource() instanceof EntityValueSource<?, ?> entityValueSource) {
            Range range = entityValueSource.getMetaPropertyPath().getRange();
            Object datatype = range.isDatatype() ? range.asDatatype() : null;
            return datatype instanceof AbstractEngineDateTimeDatatype engineDatatype ? engineDatatype : null;
        }
        Object datatype = fieldDelegate.getDatatype();
        return datatype instanceof AbstractEngineDateTimeDatatype engineDatatype ? engineDatatype : null;
    }
}
