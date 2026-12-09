/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.deployment;

import io.flowset.control.test_support.RunningEngine;
import io.flowset.control.test_support.WithRunningEngine;
import io.flowset.control.test_support.camunda7.AbstractCamunda7IntegrationTest;
import io.flowset.control.test_support.camunda7.Camunda7Container;
import io.flowset.control.test_support.camunda7.CamundaRestTestHelper;
import io.flowset.control.test_support.camunda7.dto.response.DeploymentResultDto;
import io.flowset.control.test_support.security.AuthenticatedAsUser;
import io.flowset.control.test_support.security.WithTestUser;
import io.flowset.control.test_support.security.role.deployment.TestDeploymentCreatePermissionRole;
import io.flowset.control.test_support.security.role.deployment.TestDeploymentDeletePermissionRole;
import io.jmix.core.Resources;
import io.jmix.core.security.AccessDeniedException;
import org.camunda.bpm.engine.repository.DeploymentWithDefinitions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@WithRunningEngine
public class Camunda7DeploymentServiceSecurityTest extends AbstractCamunda7IntegrationTest {

    @RunningEngine
    static Camunda7Container<?> camunda7;

    @Autowired
    DeploymentService deploymentService;

    @Autowired
    CamundaRestTestHelper camundaRestTestHelper;

    @Autowired
    Resources resources;

    @Test
    @DisplayName("Create deployment when user has deployment create permission")
    @WithTestUser(username = "test-user-secured-deployment-create", roles = TestDeploymentCreatePermissionRole.class)
    @AuthenticatedAsUser(username = "test-user-secured-deployment-create")
    void givenUserWithDeploymentCreatePermission_whenCreateDeployment_thenDeploymentCreated() {
        //given
        DeploymentContext context = createSupportRequestContext();

        //when
        DeploymentWithDefinitions deployment = deploymentService.createDeployment(context);

        //then
        assertThat(camundaRestTestHelper.findDeployment(camunda7, deployment.getId())).isNotNull();
    }

    @Test
    @DisplayName("Create deployment throws access denied when user has no deployment create permission")
    @WithTestUser(username = "test-user-secured-deployment-no-create", roles = TestDeploymentDeletePermissionRole.class)
    @AuthenticatedAsUser(username = "test-user-secured-deployment-no-create")
    void givenUserWithoutDeploymentCreatePermission_whenCreateDeployment_thenAccessDeniedThrown() {
        //given
        DeploymentContext context = createSupportRequestContext();

        //when and then
        assertThatThrownBy(() -> deploymentService.createDeployment(context))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Delete deployment by id when user has delete permission")
    @WithTestUser(username = "test-user-secured-deployment-delete", roles = TestDeploymentDeletePermissionRole.class)
    @AuthenticatedAsUser(username = "test-user-secured-deployment-delete")
    void givenUserWithDeploymentDeletePermission_whenDeleteById_thenDeploymentDeleted() {
        //given
        DeploymentResultDto deployment = camundaRestTestHelper.createDeployment(camunda7, "test_support/supportRequest.bpmn");

        //when
        deploymentService.deleteById(deployment.getId(), false, false, false);

        //then
        assertThat(camundaRestTestHelper.findDeployment(camunda7, deployment.getId())).isNull();
        assertThat(camundaRestTestHelper.getProcessesByDeploymentId(camunda7, deployment.getId())).isEmpty();
    }

    private DeploymentContext createSupportRequestContext() {
        String bpmnXml = resources.getResourceAsString("test_support/supportRequest.bpmn");
        if (bpmnXml == null) {
            throw new IllegalStateException("Resource test_support/supportRequest.bpmn not found");
        }
        return new DeploymentContext()
                .withResource("supportRequest.bpmn", new ByteArrayInputStream(bpmnXml.getBytes(StandardCharsets.UTF_8)));
    }
}
