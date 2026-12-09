/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.security.accesscontext.deployment;

import io.flowset.control.security.SpecificPermissions;
import io.jmix.core.accesscontext.SpecificOperationAccessContext;

/**
 * Grants permission to create a deployment.
 */
public class DeploymentCreateAccessContext extends SpecificOperationAccessContext {

    public DeploymentCreateAccessContext() {
        super(SpecificPermissions.DEPLOYMENT_CREATE);
    }
}
