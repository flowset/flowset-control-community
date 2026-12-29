/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.entity.filter;

import io.flowset.control.datatype.EngineDateTime;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.JmixId;
import io.jmix.core.metamodel.annotation.JmixEntity;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@JmixEntity
@Getter
@Setter
public class BatchFilter {

    @JmixGeneratedValue
    @JmixId
    protected UUID id;

    protected String batchId;

    protected String type;

    protected Boolean suspended;

    protected String createdBy;

    protected EngineDateTime startedBefore;

    protected EngineDateTime startedAfter;

    protected Boolean withFailures;

    protected Boolean withoutFailures;

    protected Boolean completed;
}
