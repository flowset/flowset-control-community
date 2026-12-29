/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.facet.urlqueryparameters;

import com.google.common.collect.ImmutableMap;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.router.QueryParameters;
import io.flowset.control.entity.filter.DeploymentFilter;
import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.flowui.component.datetimepicker.TypedDateTimePicker;
import io.jmix.flowui.component.formlayout.JmixFormLayout;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.model.InstanceContainer;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static io.flowset.control.view.util.FilterQueryParamUtils.*;

public class DeploymentListQueryParamBinder extends AbstractFilterUrlQueryParamBinder {
    public static final String NAME_PARAM = "name";
    public static final String DEPLOYED_AFTER_PARAM = "deployedAfter";
    public static final String DEPLOYED_BEFORE_PARAM = "deployedBefore";

    protected final InstanceContainer<DeploymentFilter> filterDc;
    protected final Runnable loadDelegate;

    protected TypedTextField<String> nameField;
    protected final EngineDateTimeConverter engineDateTimeConverter;
    protected TypedDateTimePicker<EngineDateTime> deployedAfterField;
    protected TypedDateTimePicker<EngineDateTime> deployedBeforeField;

    public DeploymentListQueryParamBinder(InstanceContainer<DeploymentFilter> filterDc,
                                          Runnable loadDelegate, JmixFormLayout formLayout,
                                          EngineDateTimeConverter engineDateTimeConverter) {
        super();
        this.engineDateTimeConverter = engineDateTimeConverter;
        this.filterDc = filterDc;
        this.loadDelegate = loadDelegate;

        this.nameField = (TypedTextField<String>) formLayout.getOwnComponent("nameField");
        this.deployedAfterField = (TypedDateTimePicker<EngineDateTime>) formLayout.getOwnComponent("deploymentAfterField");
        this.deployedBeforeField = (TypedDateTimePicker<EngineDateTime>) formLayout.getOwnComponent("deploymentBeforeField");

        addComponentValueChangeListener(nameField, NAME_PARAM, o -> (String) o);
        addComponentValueChangeListener(deployedAfterField, DEPLOYED_AFTER_PARAM, this::convertEngineDateTimeParamValue);
        addComponentValueChangeListener(deployedBeforeField, DEPLOYED_BEFORE_PARAM, this::convertEngineDateTimeParamValue);
    }

    /**
     * The URL keeps the date as the user sees it, by the clock of Flowset Control, so that a saved link does not
     * depend on the difference between the clocks of the engine and Flowset Control.
     */
    protected String convertEngineDateTimeParamValue(Object value) {
        return convertOffsetDateTimeParamValue(engineDateTimeConverter.toUserDateTime((EngineDateTime) value));
    }

    @Override
    protected Map<String, List<String>> getEmptyParametersMap() {
        return ImmutableMap.of(
                NAME_PARAM, Collections.emptyList(),
                DEPLOYED_AFTER_PARAM, Collections.emptyList(),
                DEPLOYED_BEFORE_PARAM, Collections.emptyList());
    }

    @Override
    public Component getComponent() {
        return null;
    }

    @Override
    public void updateState(QueryParameters queryParameters) {
        DeploymentFilter deploymentFilter = this.filterDc.getItem();

        String nameParam = getStringParam(queryParameters, NAME_PARAM);
        deploymentFilter.setNameLike(nameParam);

        OffsetDateTime deployedAfter = getOffsetDateTimeParam(queryParameters, DEPLOYED_AFTER_PARAM);
        deploymentFilter.setDeploymentAfter(engineDateTimeConverter.toEngineDateTime(deployedAfter));

        OffsetDateTime deployedBefore = getOffsetDateTimeParam(queryParameters, DEPLOYED_BEFORE_PARAM);
        deploymentFilter.setDeploymentBefore(engineDateTimeConverter.toEngineDateTime(deployedBefore));

        this.loadDelegate.run();
    }
}
