/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.test_support.security.role.deployment;

import io.flowset.control.security.SpecificPermissions;
import io.flowset.control.test_support.security.TestUiPermissionFullAccessReadRole;
import io.jmix.security.model.SecurityScope;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.security.role.annotation.SpecificPolicy;

@ResourceRole(
        name = "Test Permission: deployment create",
        code = TestDeploymentCreatePermissionRole.CODE,
        scope = SecurityScope.UI
)
public interface TestDeploymentCreatePermissionRole extends TestUiPermissionFullAccessReadRole {

    String CODE = "test-deployment-create-permission";

    @SpecificPolicy(resources = SpecificPermissions.DEPLOYMENT_CREATE)
    void deploymentCreate();
}
