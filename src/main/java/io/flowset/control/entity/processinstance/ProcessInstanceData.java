/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.entity.processinstance;

import io.flowset.control.annotation.EngineProperty;
import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.entity.engine.EngineFamily;
import io.jmix.core.MetadataTools;
import io.jmix.core.metamodel.annotation.*;
import lombok.Getter;
import lombok.Setter;


@Getter
@Setter
@JmixEntity(name = "bpm_ProcessInstanceData")
public class ProcessInstanceData extends RuntimeProcessInstanceData {

    protected String deleteReason;

    protected String tenantId;

    protected String processDefinitionKey;

    protected String processDefinitionName;

    protected Integer processDefinitionVersion;

    @EngineProperty(supportedFamilies = EngineFamily.CAMUNDA_7)
    protected String rootProcessInstanceId;

    protected String superProcessInstanceId;

    protected EngineDateTime endTime;

    protected EngineDateTime startTime;

    protected Boolean complete = false;

    @EngineProperty(supportedFamilies = EngineFamily.CAMUNDA_7)
    protected Boolean internallyTerminated = false;

    @EngineProperty(supportedFamilies = EngineFamily.CAMUNDA_7)
    protected Boolean externallyTerminated = false;

    public Boolean getFinished() {
        return endTime != null;
    }

    @JmixProperty
    public ProcessInstanceState getState() {
        if (complete || internallyTerminated || externallyTerminated) {
            return ProcessInstanceState.COMPLETED;
        }
        if (suspended) {
            return ProcessInstanceState.SUSPENDED;
        }
        return ProcessInstanceState.ACTIVE;
    }

    @InstanceName
    @DependsOnProperties({"instanceId"})
    public String getInstanceName(MetadataTools metadataTools) {
        return String.format("Process Instance %s",
                metadataTools.format(instanceId));
    }
}
