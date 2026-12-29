/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.uicomponent;

import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.security.UserTimeZoneResolver;
import io.jmix.core.DateTimeTransformations;
import io.jmix.core.MessageTools;
import io.jmix.core.MetadataTools;
import io.jmix.core.TimeSource;
import io.jmix.core.entity.annotation.IgnoreUserTimeZone;
import io.jmix.core.metamodel.model.MetaProperty;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.component.HasZoneId;
import io.jmix.flowui.data.DataAwareComponentsTools;
import io.jmix.flowui.data.EntityValueSource;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Makes date and time fields bound to entity attributes use the same time zone as the dates shown in data grids:
 * the time zone resolved by {@link UserTimeZoneResolver}.
 * <p>
 * The standard implementation falls back to the time zone of the browser when the user has no time zone selected,
 * while data grids fall back to the time zone of the Flowset Control server, so the same date could be shown
 * differently in a data grid and in a field.
 */
@Primary
@Component("control_DataAwareComponentsTools")
public class ControlDataAwareComponentsTools extends DataAwareComponentsTools {

    protected final UserTimeZoneResolver userTimeZoneResolver;

    public ControlDataAwareComponentsTools(CurrentAuthentication currentAuthentication,
                                           MessageTools messageTools,
                                           TimeSource timeSource,
                                           DateTimeTransformations dateTimeTransformations,
                                           MetadataTools metadataTools,
                                           UserTimeZoneResolver userTimeZoneResolver) {
        super(currentAuthentication, messageTools, timeSource, dateTimeTransformations, metadataTools);
        this.userTimeZoneResolver = userTimeZoneResolver;
    }

    @Override
    public void setupZoneId(HasZoneId component, EntityValueSource<?, ?> valueSource) {
        if (component.getZoneId() != null) {
            return;
        }
        MetaProperty metaProperty = valueSource.getMetaPropertyPath().getMetaProperty();
        Class<?> javaType = metaProperty.getRange().asDatatype().getJavaClass();
        if (!EngineDateTime.class.equals(javaType) && !dateTimeTransformations.isDateTypeSupportsTimeZones(javaType)) {
            return;
        }
        Boolean ignoreUserTimeZone = metadataTools.getMetaAnnotationValue(metaProperty, IgnoreUserTimeZone.class);
        if (!Boolean.TRUE.equals(ignoreUserTimeZone)) {
            component.setZoneId(userTimeZoneResolver.getTimeZone().toZoneId());
        }
    }
}
