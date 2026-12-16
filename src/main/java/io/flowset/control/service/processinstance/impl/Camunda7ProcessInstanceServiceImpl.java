/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.processinstance.impl;

import feign.FeignException;
import feign.utils.ExceptionUtils;
import io.flowset.control.entity.batch.BatchData;
import io.flowset.control.service.processinstance.ProcessInstanceBulkTerminateContext;
import io.jmix.core.Sort;
import io.flowset.control.entity.filter.ProcessInstanceFilter;
import io.flowset.control.entity.processinstance.ProcessInstanceData;
import io.flowset.control.entity.processinstance.RuntimeProcessInstanceData;
import io.flowset.control.entity.variable.VariableInstanceData;
import io.flowset.control.exception.EngineConnectionFailedException;
import io.flowset.control.exception.EngineNotSelectedException;
import io.flowset.control.mapper.BatchMapper;
import io.flowset.control.mapper.ProcessInstanceMapper;
import io.flowset.control.service.engine.EngineTenantProvider;
import io.flowset.control.service.processinstance.ProcessInstanceLoadContext;
import io.flowset.control.service.processinstance.ProcessInstanceService;
import io.flowset.control.service.engine.EngineServiceDelegate;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.camunda.bpm.engine.history.HistoricProcessInstance;
import org.camunda.bpm.engine.runtime.Execution;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.runtime.ProcessInstanceQuery;
import org.camunda.bpm.engine.variable.VariableMap;
import org.camunda.community.rest.client.api.HistoryApiClient;
import org.camunda.community.rest.client.api.ProcessInstanceApiClient;
import org.camunda.community.rest.client.model.*;
import org.camunda.community.rest.impl.RemoteHistoryService;
import org.camunda.community.rest.impl.RemoteRuntimeService;
import org.springframework.http.ResponseEntity;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

import static io.flowset.control.service.variable.VariableUtils.createVariableMap;
import static io.flowset.control.util.EngineRestUtils.getCountResult;
import static io.flowset.control.util.ExceptionUtils.isConnectionError;
import static io.flowset.control.util.QueryUtils.*;

@Slf4j
@EngineServiceDelegate
@Service("control_Camunda7ProcessInstanceService")
public class Camunda7ProcessInstanceServiceImpl implements ProcessInstanceService {
    protected final RemoteRuntimeService remoteRuntimeService;
    protected final RemoteHistoryService historyService;
    protected final ProcessInstanceApiClient processInstanceApiClient;
    protected final HistoryApiClient historyApiClient;
    protected final BatchMapper batchMapper;
    protected final ProcessInstanceMapper processInstanceMapper;
    protected final EngineTenantProvider engineTenantProvider;

    public Camunda7ProcessInstanceServiceImpl(RemoteRuntimeService remoteRuntimeService,
                                              RemoteHistoryService historyService,
                                              ProcessInstanceApiClient processInstanceApiClient,
                                              HistoryApiClient historyApiClient,
                                              BatchMapper batchMapper,
                                              ProcessInstanceMapper processInstanceMapper,
                                              EngineTenantProvider engineTenantProvider) {
        this.remoteRuntimeService = remoteRuntimeService;
        this.historyService = historyService;
        this.processInstanceApiClient = processInstanceApiClient;
        this.historyApiClient = historyApiClient;
        this.batchMapper = batchMapper;
        this.processInstanceMapper = processInstanceMapper;
        this.engineTenantProvider = engineTenantProvider;
    }

    @Override
    public List<ProcessInstanceData> findAllHistoricInstances(ProcessInstanceLoadContext context) {
        try {
            HistoricProcessInstanceQueryDto queryDto = createHistoryProcessInstanceQueryDto(context.getFilter(), context.getSort());
            ResponseEntity<List<HistoricProcessInstanceDto>> responseEntity = historyApiClient.queryHistoricProcessInstances(context.getFirstResult(), context.getMaxResults(),
                    queryDto);
            if (responseEntity.getStatusCode().is2xxSuccessful()) {
                List<HistoricProcessInstanceDto> processInstances = Optional.ofNullable(responseEntity.getBody()).orElse(List.of());

                List<String> instancesWithIncidents = context.isLoadIncidents() ? findRunningInstancesWithIncidents(processInstances) : List.of();

                return processInstances
                        .stream()
                        .map(source -> {
                            ProcessInstanceData processInstanceData = processInstanceMapper.fromHistoryProcessInstanceDto(source);
                            processInstanceData.setHasIncidents(instancesWithIncidents.contains(source.getId()));
                            return processInstanceData;
                        })
                        .toList();
            } else {
                log.error("Unable to load historic process instances, status code: {}", responseEntity.getStatusCode());
                return List.of();
            }
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load historic process instances because BPM engine not selected");
                return List.of();
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to load historic process instances because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }

    }

    @Override
    public List<RuntimeProcessInstanceData> findAllRuntimeInstances(ProcessInstanceLoadContext loadContext) {
        try {
            ProcessInstanceQuery processInstanceQuery = remoteRuntimeService.createProcessInstanceQuery();

            addRuntimeFilters(processInstanceQuery, loadContext.getFilter());
            addRuntimeSort(processInstanceQuery, loadContext.getSort());

            List<ProcessInstance> processInstances;
            if (loadContext.getFirstResult() != null && loadContext.getMaxResults() != null) {
                processInstances = processInstanceQuery.listPage(loadContext.getFirstResult(), loadContext.getMaxResults());
            } else {
                processInstances = processInstanceQuery.list();
            }

            List<String> instancesWithIncidents = loadContext.isLoadIncidents() ? findRuntimeInstancesWithIncidents(processInstances) : List.of();

            return processInstances
                    .stream()
                    .map(source -> {
                        RuntimeProcessInstanceData processInstanceData = processInstanceMapper.toRuntimeProcessInstanceData(source);
                        processInstanceData.setHasIncidents(instancesWithIncidents.contains(source.getId()));
                        return processInstanceData;
                    })
                    .toList();

        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load runtime process instances because BPM engine not selected");
                return List.of();
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to load runtime process instances because of connection error: {}", e.getMessage());
                return List.of();
            }
            throw e;
        }
    }

    @Override
    public long getHistoricInstancesCount(ProcessInstanceFilter filter) {
        HistoricProcessInstanceQueryDto queryDto = createHistoryProcessInstanceQueryDto(filter, null);
        try {
            ResponseEntity<CountResultDto> responseEntity = historyApiClient.queryHistoricProcessInstancesCount(queryDto);

            if (responseEntity.getStatusCode().is2xxSuccessful()) {
                return getCountResult(responseEntity.getBody());
            }
            log.warn("Unable to load historic process instances count, status code: '{}'", responseEntity.getStatusCode().value());
            return 0;

        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load historic process instances count because BPM engine not selected");
                return 0;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to load historic process instances count because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public long getRuntimeInstancesCount(ProcessInstanceFilter filter) {
        try {
            ProcessInstanceQuery processInstanceQuery = remoteRuntimeService.createProcessInstanceQuery();

            addRuntimeFilters(processInstanceQuery, filter);

            return processInstanceQuery.count();
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load runtime process instances count because BPM engine not selected");
                return 0;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to load runtime process instances count because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public ProcessInstanceData getProcessInstanceById(String processInstanceId) {
        try {
            ResponseEntity<HistoricProcessInstanceDto> responseEntity = historyApiClient.getHistoricProcessInstance(processInstanceId);

            if (responseEntity.getStatusCode().is2xxSuccessful() && responseEntity.hasBody()) {
                return processInstanceMapper.fromHistoryProcessInstanceDto(responseEntity.getBody());

            } else {
                log.warn("Unable to load historic process instance by id '{}', status code: '{}'", processInstanceId, responseEntity.getStatusCode().value());
                return null;
            }
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load process instance by id '{}' because BPM engine not selected", processInstanceId);
                return null;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to load process instance by id '{}' because of connection error: {}", processInstanceId, e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            if (rootCause instanceof FeignException feignException && feignException.status() == 404) {
                log.warn("Process instance by id '{}' not found: {}", processInstanceId, e.getMessage());
                return null;
            }
            throw e;
        }
    }

    @Override
    public ProcessInstanceData startProcessByDefinitionId(String processDefinitionId, Collection<VariableInstanceData> variableInstances,
                                                          @Nullable String businessKey) {
        try {
            VariableMap variables = createVariableMap(variableInstances);
            ProcessInstance processInstance;
            if (businessKey != null) {
                processInstance = remoteRuntimeService.startProcessInstanceById(processDefinitionId, businessKey, variables);
            } else {
                processInstance = remoteRuntimeService.startProcessInstanceById(processDefinitionId, variables);
            }

            return mapFromModelWithDetails(processInstance);
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load start process by definitionId by id '{}' because BPM engine not selected", processDefinitionId);
                return null;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to start process by definitionId by id '{}' because of connection error: {}", processDefinitionId, e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public void suspendById(String processInstanceId) {
        try {
            remoteRuntimeService.suspendProcessInstanceById(processInstanceId);
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load suspend instance by id '{}' because BPM engine not selected", processInstanceId);
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to suspend process instance by id '{}' because of connection error: {}", processInstanceId, e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public void activateById(String processInstanceId) {
        try {
            remoteRuntimeService.activateProcessInstanceById(processInstanceId);
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load activate instance by id '{}' because BPM engine not selected", processInstanceId);
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to activate process instance by id '{}' because of connection error: {}", processInstanceId, e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public void terminateById(String processInstanceId) {
        try {
            remoteRuntimeService.deleteProcessInstance(processInstanceId, null, false, true);
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load terminate instance by id '{}' because BPM engine not selected", processInstanceId);
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to terminate process instance by id '{}' because of connection error: {}", processInstanceId, e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    @Nullable
    public BatchData terminateByIdsAsync(ProcessInstanceBulkTerminateContext context) {
        try {
            ResponseEntity<BatchDto> response = processInstanceApiClient.deleteProcessInstancesAsyncOperation(
                    new DeleteProcessInstancesDto()
                            .processInstanceIds(context.getProcessInstanceIds())
                            .deleteReason(context.getReason())
                            .skipCustomListeners(BooleanUtils.toBoolean(context.getSkipCustomListeners()))
                            .skipSubprocesses(BooleanUtils.toBoolean(context.getSkipSubprocesses()))
                            .skipIoMappings(BooleanUtils.toBoolean(context.getSkipIoMappings()))
            );
            if (!response.getStatusCode().is2xxSuccessful()) {
                log.error("Unable to terminate process instances by ids '{}', status code: {}",
                        context.getProcessInstanceIds(), response.getStatusCode());
                return null;
            }
            BatchDto batchDto = response.getBody();
            return batchDto != null ? batchMapper.fromBatchDto(batchDto) : null;
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load terminate instances by ids because BPM engine not selected");
                return null;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to terminate process instances because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    @Nullable
    public BatchData activateByIdsAsync(List<String> processInstancesIds) {
        try {
            ResponseEntity<BatchDto> response = processInstanceApiClient.updateSuspensionStateAsyncOperation(
                    new ProcessInstanceSuspensionStateAsyncDto()
                            .processInstanceIds(processInstancesIds));
            if (!response.getStatusCode().is2xxSuccessful()) {
                log.error("Unable to activate process instances by ids '{}', status code: {}",
                        processInstancesIds, response.getStatusCode());
                return null;
            }
            BatchDto batchDto = response.getBody();
            return batchDto != null ? batchMapper.fromBatchDto(batchDto) : null;
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load activate instances by ids '{}' because BPM engine not selected", processInstancesIds);
                return null;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to terminate process instances because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    @Nullable
    public BatchData suspendByIdsAsync(List<String> processInstancesIds) {
        try {
            ResponseEntity<BatchDto> response = processInstanceApiClient.updateSuspensionStateAsyncOperation(
                    new ProcessInstanceSuspensionStateAsyncDto()
                            .processInstanceIds(processInstancesIds)
                            .suspended(true));
            if (!response.getStatusCode().is2xxSuccessful()) {
                log.error("Unable to suspend process instances by ids '{}', status code: {}",
                        processInstancesIds, response.getStatusCode());
                return null;
            }
            BatchDto batchDto = response.getBody();
            return batchDto != null ? batchMapper.fromBatchDto(batchDto) : null;
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to load suspend instances by ids '{}' because BPM engine not selected", processInstancesIds);
                return null;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to suspend process instances because of connection error: {}", e.getMessage());
                throw new EngineConnectionFailedException(e.getMessage(), -1, e.getMessage());
            }
            throw e;
        }
    }

    @Override
    public long getCountByProcessDefinitionId(String processDefinitionId) {
        try {
            String currentUserTenantId = engineTenantProvider.getCurrentUserTenantId();
            ResponseEntity<CountResultDto> processInstancesCount = processInstanceApiClient.getProcessInstancesCount(
                    null, null, null,
                    null, processDefinitionId, null,
                    null, null, null,
                    null, null, null,
                    null, null, null,
                    null, null, null,
                    null, null, currentUserTenantId,
                    null, null, null,
                    null, null, null,
                    null, null, null
            );
            if (processInstancesCount.getStatusCode().is2xxSuccessful()) {
                return getCountResult(processInstancesCount.getBody());
            }
            return -1;
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to get process instance count by process definition id '{}' because BPM engine not selected", processDefinitionId);
                return -1;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to get process instance count by process definition id '{}' because of connection error: {}", processDefinitionId, e.getMessage());
                return -1;
            }
            throw e;
        }
    }

    @Override
    public long getCountByDeploymentId(String deploymentId) {
        try {
            String currentUserTenantId = engineTenantProvider.getCurrentUserTenantId();
            ResponseEntity<CountResultDto> processInstancesCount = processInstanceApiClient.getProcessInstancesCount(
                    null, null, null,
                    null, null, null,
                    null, null, deploymentId,
                    null, null, null,
                    null, null, null,
                    null, null, null,
                    null, null, currentUserTenantId,
                    null, null, null,
                    null, null, null,
                    null, null, null
            );
            CountResultDto countResultDto = processInstancesCount.getBody();
            if (processInstancesCount.getStatusCode().is2xxSuccessful() && countResultDto != null) {
                return getCountResult(countResultDto);
            }
            return -1;
        } catch (Exception e) {
            Throwable rootCause = ExceptionUtils.getRootCause(e);
            if (rootCause instanceof EngineNotSelectedException) {
                log.warn("Unable to get process instance count by deployment id '{}' because BPM engine not selected", deploymentId);
                return -1;
            }
            if (isConnectionError(rootCause)) {
                log.error("Unable to get process instance count by deployment id '{}' because of connection error: {}", deploymentId, e.getMessage());
                return -1;
            }
            throw e;
        }
    }

    @Override
    public long getCountByProcessDefinitionKey(String processDefinitionKey) {
        String currentUserTenantId = engineTenantProvider.getCurrentUserTenantId();
        ResponseEntity<CountResultDto> processInstancesCount = processInstanceApiClient.getProcessInstancesCount(
                null, null, null,
                null, null, processDefinitionKey,
                null, null, null,
                null, null, null,
                null, null, null,
                null, null, null,
                null, null, currentUserTenantId,
                null, null, null,
                null, null, null,
                null, null, null
        );
        if (processInstancesCount.getStatusCode().is2xxSuccessful()) {
            return getCountResult(processInstancesCount.getBody());
        }
        return -1;
    }

    protected HistoricProcessInstanceQueryDto createHistoryProcessInstanceQueryDto(@Nullable ProcessInstanceFilter filter, @Nullable Sort sort) {
        HistoricProcessInstanceQueryDto processInstanceQuery = new HistoricProcessInstanceQueryDto();

        addTenant(processInstanceQuery, engineTenantProvider::getCurrentUserTenantId);
        addHistoryFilters(processInstanceQuery, filter);
        addHistorySort(processInstanceQuery, sort);

        return processInstanceQuery;
    }

    protected ProcessInstanceData mapFromModelWithDetails(ProcessInstance responseModel) {
        ProcessInstanceData processInstanceData = processInstanceMapper.fromProcessInstanceModel(responseModel);
        HistoricProcessInstance historicProcessInstance = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(responseModel.getProcessInstanceId())
                .singleResult();
        if (historicProcessInstance != null) {
            processInstanceData.setEndTime(dateToOffsetDateTime(historicProcessInstance.getEndTime()));
            processInstanceData.setStartTime(dateToOffsetDateTime(historicProcessInstance.getStartTime()));
            processInstanceData.setProcessDefinitionName(historicProcessInstance.getProcessDefinitionName());
            processInstanceData.setBusinessKey(historicProcessInstance.getBusinessKey());
            processInstanceData.setDeleteReason(historicProcessInstance.getDeleteReason());
            processInstanceData.setProcessDefinitionKey(historicProcessInstance.getProcessDefinitionKey());
            processInstanceData.setProcessDefinitionVersion(historicProcessInstance.getProcessDefinitionVersion());
        }
        return processInstanceData;
    }

    protected List<String> findRunningInstancesWithIncidents(List<HistoricProcessInstanceDto> processInstances) {
        Set<String> activeInstanceIds = processInstances
                .stream()
                .filter(historicProcessInstance -> historicProcessInstance.getEndTime() == null)
                .map(HistoricProcessInstanceDto::getId)
                .collect(Collectors.toSet());

        return loadInstancesWithIncidents(activeInstanceIds);
    }


    protected List<String> findRuntimeInstancesWithIncidents(List<ProcessInstance> processInstances) {
        Set<String> activeInstanceIds = processInstances.stream()
                .map(Execution::getId)
                .collect(Collectors.toSet());
        return loadInstancesWithIncidents(activeInstanceIds);
    }

    protected List<String> loadInstancesWithIncidents(Set<String> activeInstanceIds) {
        List<ProcessInstance> instancesWithIncidents = remoteRuntimeService.createProcessInstanceQuery()
                .withIncident()
                .processInstanceIds(activeInstanceIds)
                .listPage(0, activeInstanceIds.size());

        return instancesWithIncidents.stream().map(ProcessInstance::getId).toList();
    }

    OffsetDateTime dateToOffsetDateTime(Date value) {
        if (value == null) {
            return null;
        }

        return value.toInstant().atOffset(ZoneOffset.UTC);
    }
}
