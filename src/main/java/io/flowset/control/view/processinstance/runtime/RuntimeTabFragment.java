/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.view.processinstance.runtime;

import com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.data.event.SortEvent;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import com.vaadin.flow.theme.lumo.LumoUtility;
import io.flowset.control.view.util.ComponentHelper;
import io.jmix.core.DataLoadContext;
import io.jmix.core.LoadContext;
import io.jmix.core.Messages;
import io.jmix.core.Metadata;
import io.jmix.flowui.DialogWindows;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Fragments;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.component.checkbox.JmixCheckbox;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.grid.TreeDataGrid;
import io.jmix.flowui.component.tabsheet.JmixTabSheet;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.fragment.FragmentDescriptor;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.kit.action.ActionVariant;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.*;
import io.flowset.control.entity.activity.ActivityInstanceTreeItem;
import io.flowset.control.entity.engine.EngineType;
import io.flowset.control.entity.filter.*;
import io.flowset.control.entity.processinstance.ProcessInstanceData;
import io.flowset.control.entity.processinstance.ProcessInstanceState;
import io.flowset.control.entity.variable.ObjectTypeInfo;
import io.flowset.control.entity.variable.VariableInstanceData;
import io.flowset.control.entity.variable.VariableValueInfo;
import io.flowset.control.service.engine.EngineService;
import io.flowset.control.service.externaltask.ExternalTaskService;
import io.flowset.control.service.incident.IncidentService;
import io.flowset.control.service.job.JobService;
import io.flowset.control.service.usertask.UserTaskService;
import io.flowset.control.service.variable.VariableLoadContext;
import io.flowset.control.service.variable.VariableService;
import io.flowset.control.view.processinstance.LazyTabContent;
import io.flowset.control.view.processinstance.event.*;
import io.flowset.control.view.processinstance.runtime.variable.VariableNameColumnFragment;
import io.flowset.control.view.processvariable.VariableInstanceDataDetail;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import io.flowset.control.view.util.VariableValueFormatter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;


@FragmentDescriptor("runtime-tab-fragment.xml")
public class RuntimeTabFragment extends Fragment<HorizontalLayout> {
    @Autowired
    protected VariableValueFormatter variableValueFormatter;

    public static final String VARIABLES_TAB_ID = "runtimeVariablesTab";
    public static final String USER_TASKS_TAB_ID = "userTasksTab";
    public static final String JOBS_TAB_ID = "jobsTab";
    public static final String EXTERNAL_TASKS_TAB_ID = "externalTasksTab";
    public static final String INCIDENTS_TAB_ID = "incidentsTab";

    public static final int VARIABLES_TAB_IDX = 0;

    @Autowired
    protected Metadata metadata;
    @Autowired
    protected Fragments fragments;
    @Autowired
    protected DialogWindows dialogWindows;
    @Autowired
    protected VariableService variableService;
    @Autowired
    protected UserTaskService userTaskService;
    @Autowired
    protected ExternalTaskService externalTaskService;
    @Autowired
    protected JobService jobService;
    @Autowired
    protected IncidentService incidentService;
    @Autowired
    protected Dialogs dialogs;
    @Autowired
    protected Messages messages;
    @Autowired
    protected ComponentHelper componentHelper;
    @Autowired
    protected EngineService engineService;


    @ViewComponent
    protected MessageBundle messageBundle;
    @ViewComponent
    protected CollectionContainer<ActivityInstanceTreeItem> runtimeActivityInstancesDc;
    @ViewComponent
    protected InstanceContainer<ProcessInstanceData> processInstanceDataDc;
    @ViewComponent
    protected CollectionLoader<VariableInstanceData> runtimeVariablesDl;
    @ViewComponent
    protected DataGrid<VariableInstanceData> runtimeVariablesGrid;
    @ViewComponent
    protected TreeDataGrid<ActivityInstanceTreeItem> activityInstancesTree;
    @ViewComponent
    protected JmixTabSheet runtimeTabsheet;
    @ViewComponent
    protected VerticalLayout activityTreeContainer;
    @ViewComponent
    protected HorizontalLayout executionVariablesBox;
    @ViewComponent
    protected JmixCheckbox executionVariablesCheckbox;

    protected VariableFilter variableFilter;
    protected boolean variablesReloadRequired;
    protected List<RuntimeTabType> tabTypes = new ArrayList<>();

    @Subscribe
    public void onReady(ReadyEvent event) {
        activityTreeContainer.addClassNames(LumoUtility.Padding.Top.SMALL, LumoUtility.Padding.Right.SMALL);
    }

    @Subscribe(target = Target.HOST_CONTROLLER)
    public void onHostBeforeShow(View.BeforeShowEvent event) {
        ProcessInstanceData item = processInstanceDataDc.getItem();
        if (item.getState() != ProcessInstanceState.COMPLETED) {
            this.variableFilter = metadata.create(VariableFilter.class);
            this.variableFilter.setProcessInstanceId(item.getInstanceId());

            setVariablesDefaultSort();

            removeCreatedTabs();
            tabTypes = resolveTabTypes(engineService.getSelectedEngineType());
            for (int i = 0; i < tabTypes.size(); i++) {
                initTab(tabTypes.get(i), i);
            }
            updateVariablesTabCaption(VARIABLES_TAB_IDX);

            activityInstancesTree.expand(runtimeActivityInstancesDc.getItems());
            runtimeVariablesDl.load();

            loadAndUpdateVariablesCount();
            loadAndUpdateUserTasksCount();
            loadAndUpdateJobsCount();
            loadAndUpdateExternalTasksCount();
            loadAndUpdateIncidentsCount();
        }
    }

    /**
     * Returns the runtime tabs shown for the engine type, in the order of the tab sheet.
     *
     * @param engineType the type of the selected engine, or {@code null} if no engine is selected
     * @return the tab types
     */
    protected List<RuntimeTabType> resolveTabTypes(@Nullable EngineType engineType) {
        List<RuntimeTabType> types = new ArrayList<>(List.of(RuntimeTabType.VARIABLES, RuntimeTabType.USER_TASKS,
                RuntimeTabType.JOBS));
        if (engineType == null || engineType.isCamunda7Compatible()) {
            types.add(RuntimeTabType.EXTERNAL_TASKS);
            types.add(RuntimeTabType.INCIDENTS);
        }
        return types;
    }

    protected void removeCreatedTabs() {
        runtimeTabsheet.setSelectedIndex(VARIABLES_TAB_IDX);
        for (int i = tabTypes.size() - 1; i > VARIABLES_TAB_IDX; i--) {
            runtimeTabsheet.remove(i);
        }
    }

    protected void initTab(RuntimeTabType type, int idx) {
        switch (type) {
            case VARIABLES -> {
                // Declared in the descriptor.
            }
            case USER_TASKS -> initUserTasksTab(idx);
            case JOBS -> initJobsTab(idx);
            case EXTERNAL_TASKS -> initExternalTasksTab(idx);
            case INCIDENTS -> initIncidentsTab(idx);
        }
    }

    protected void initIncidentsTab(int idx) {
        Tab incidentsTab = createTab(INCIDENTS_TAB_ID, "incidentsTabCaption", VaadinIcon.WARNING);
        runtimeTabsheet.add(incidentsTab, componentHelper.createLazyTabContent(this::createIncidentsFragment), idx);
    }

    @Subscribe("runtimeTabsheet")
    public void onRuntimeTabsheetSelectedChange(final JmixTabSheet.SelectedChangeEvent event) {
        Tab selectedTab = event.getSelectedTab();
        String tabId = selectedTab != null ? selectedTab.getId().orElse(null) : null;
        if (Strings.CS.equals(tabId, VARIABLES_TAB_ID)) {
            if (variablesReloadRequired) {
                variablesReloadRequired = false;
                runtimeVariablesDl.load();
            }
        } else if (Strings.CS.equals(tabId, USER_TASKS_TAB_ID)) {
            Component tabContent = getTabContent(selectedTab);
            if (tabContent instanceof RuntimeUserTasksTabFragment userTasksFragment) {
                userTasksFragment.refreshIfChanged(getSelectedActivityInstanceId());
            }
        } else if (Strings.CS.equals(tabId, JOBS_TAB_ID)) {
            Component tabContent = getTabContent(selectedTab);
            if (tabContent instanceof JobsTabFragment jobsTabFragment) {
                jobsTabFragment.refreshIfChanged(getSelectedActivityId());
            }
        } else if (Strings.CS.equals(tabId, EXTERNAL_TASKS_TAB_ID)) {
            Component tabContent = getTabContent(selectedTab);
            if (tabContent instanceof ExternalTasksTabFragment externalTasksTabFragment) {
                externalTasksTabFragment.refreshIfChanged(getSelectedActivityId());
            }
        } else if (Strings.CS.equals(tabId, INCIDENTS_TAB_ID)) {
            Component tabContent = getTabContent(selectedTab);
            if (tabContent instanceof RuntimeIncidentsTabFragment incidentsTabFragment) {
                incidentsTabFragment.refreshIfChanged(getSelectedActivityId());
            }
        }
    }

    @EventListener
    public void handleUserTaskCountUpdate(UserTaskCountUpdateEvent event) {
        updateUserTasksTabCaption(event.getCount());
    }

    @EventListener
    public void handleIncidentCountUpdate(IncidentCountUpdateEvent event) {
        updateIncidentsTabCaption(event.getCount());
    }

    @EventListener
    public void handleIncidentUpdate(IncidentUpdateEvent event) {
        loadAndUpdateIncidentsCount();
    }

    @EventListener
    public void handleJobRetriesUpdate(JobRetriesUpdateEvent event) {
        loadAndUpdateJobsCount();
        loadAndUpdateIncidentsCount();
    }

    @EventListener
    public void handleExternalTaskRetriesUpdate(ExternalTaskRetriesUpdateEvent event) {
        loadAndUpdateExternalTasksCount();
        loadAndUpdateIncidentsCount();
    }

    @EventListener
    public void handleJobCountUpdate(JobCountUpdateEvent event) {
        updateJobsTabCaption(event.getCount());
    }

    @EventListener
    public void handleExternalTaskCountUpdate(ExternalTaskCountUpdateEvent event) {
        updateExternalTasksTabCaption(event.getCount());
    }

    @Install(to = "activityInstancesTree.activityId", subject = "tooltipGenerator")
    protected String activityInstancesTreeActivityIdTooltipGenerator(final ActivityInstanceTreeItem activityInstanceTreeItem) {
        if (activityInstanceTreeItem.getParentActivityInstance() == null) {
            return messageBundle.formatMessage("rootActivityInstanceTreeItem.tooltip", activityInstanceTreeItem.getActivityName());
        }
        return String.format("%s: %s", activityInstanceTreeItem.getActivityType(), activityInstanceTreeItem.getActivityName());
    }

    @Supply(to = "runtimeVariablesGrid.value", subject = "renderer")
    protected Renderer<VariableInstanceData> runtimeVariablesGridValueRenderer() {
        return new TextRenderer<>(this::getVariableValueColumnText);
    }

    @Install(to = "runtimeVariablesGrid.value", subject = "tooltipGenerator")
    protected String runtimeVariablesGridValueIdTooltipGenerator(final VariableInstanceData variableInstanceData) {
        return getVariableValueColumnText(variableInstanceData);
    }

    @Supply(to = "runtimeVariablesGrid.name", subject = "renderer")
    protected Renderer<VariableInstanceData> runtimeVariablesGridNameRenderer() {
        return new ComponentRenderer<>(variableInstanceData -> {
            VariableNameColumnFragment fragment = fragments.create(this, VariableNameColumnFragment.class);
            fragment.setItem(variableInstanceData);
            fragment.setSaveEnabled(true);
            fragment.setProcessInstance(processInstanceDataDc.getItem());
            fragment.setScopeLabelProvider(this::getVariableScopeColumnText);
            fragment.setAfterSaveHandler(runtimeVariablesDl::load);
            return fragment;
        });
    }

    @Supply(to = "runtimeVariablesGrid.scope", subject = "renderer")
    protected Renderer<VariableInstanceData> runtimeVariablesGridScopeRenderer() {
        return new TextRenderer<>(this::getVariableScopeColumnText);
    }

    @Install(to = "runtimeVariablesGrid.scope", subject = "tooltipGenerator")
    protected String runtimeVariablesGridScopeTooltipGenerator(final VariableInstanceData variableInstanceData) {
        String executionId = variableInstanceData.getExecutionId();
        if (variableInstanceData.getActivityInstanceId() != null || executionId == null) {
            return getVariableScopeColumnText(variableInstanceData);
        }

        ActivityInstanceTreeItem transitionItem = findTransitionInstance(executionId);
        if (transitionItem == null) {
            return messageBundle.formatMessage("executionScopeTooltip.execution", executionId);
        }

        String activityLabel = getActivityLabel(transitionItem, "%s (%s)");

        return messageBundle.formatMessage("executionScopeTooltip.executionWithActivity", executionId, activityLabel);
    }

    @Install(to = "runtimeVariablesGrid.create", subject = "viewConfigurer")
    protected void runtimeVariablesGridCreateViewConfigurer(final VariableInstanceDataDetail view) {
        ActivityInstanceTreeItem selectedItem = activityInstancesTree.getSingleSelectedItem();
        String processInstanceId = processInstanceDataDc.getItem().getInstanceId();

        String selectedExecutionId = selectedItem != null ? selectedItem.getScopeExecutionId() : null;
        String scopeExecutionId = StringUtils.defaultIfEmpty(selectedExecutionId, processInstanceId);

        view.setNewVariable(true);
        view.setSaveEnabled(true);
        view.setValidationEnabled(true);
        view.setProcessInstance(processInstanceDataDc.getItem());
        view.setLocalFlagEnabled(!Strings.CS.equals(scopeExecutionId, processInstanceId));
        view.setLocalExecutionId(scopeExecutionId);
    }

    @Install(to = "runtimeVariablesGrid.create", subject = "afterSaveHandler")
    protected void runtimeVariablesGridCreateAfterSaveHandler(final VariableInstanceData variableInstanceData) {
        ActivityInstanceTreeItem selectedItem = activityInstancesTree.getSingleSelectedItem();

        // Show execution variables so that the created local variable is visible in the grid.
        if (selectedItem != null && isExecutionVariablesAvailable(selectedItem)
                && Strings.CS.equals(variableInstanceData.getExecutionId(), selectedItem.getScopeExecutionId())) {
            executionVariablesCheckbox.setValue(true);
            updateVariableFilter(selectedItem, true);
        }

        runtimeVariablesDl.load();
        loadAndUpdateVariablesCount();
    }

    @Install(to = "runtimeVariablesGrid.create", subject = "initializer")
    protected void runtimeVariablesGridCreateInitializer(final VariableInstanceData variableInstanceData) {
        VariableValueInfo variableValueInfo = metadata.create(VariableValueInfo.class);
        ObjectTypeInfo objectTypeInfo = metadata.create(ObjectTypeInfo.class);
        variableValueInfo.setObject(objectTypeInfo);
        variableInstanceData.setValueInfo(variableValueInfo);
        variableInstanceData.setExecutionId(processInstanceDataDc.getItem().getInstanceId());
    }

    @Install(to = "runtimeVariablesGrid.edit", subject = "viewConfigurer")
    protected void runtimeVariablesGridEditViewConfigurer(final VariableInstanceDataDetail view) {
        VariableInstanceData variableInstanceData = runtimeVariablesGrid.getSingleSelectedItem();
        if (variableInstanceData == null) {
            return;
        }

        view.setSaveEnabled(true);
        view.setValidationEnabled(true);
        view.setLocalFlagEnabled(true);
        view.setProcessInstance(processInstanceDataDc.getItem());
        view.setScopeLabelProvider(this::getVariableScopeColumnText);
    }

    @Install(to = "runtimeVariablesGrid.edit", subject = "afterSaveHandler")
    protected void runtimeVariablesGridEditAfterSaveHandler(final VariableInstanceData variableInstanceData) {
        runtimeVariablesDl.load();
    }

    @Subscribe("runtimeVariablesGrid.remove")
    public void onRuntimeVariablesGridRemove(final ActionPerformedEvent event) {
        Set<VariableInstanceData> variableItems = runtimeVariablesGrid.getSelectedItems();
        if (variableItems.isEmpty()) {
            return;
        }

        dialogs.createOptionDialog()
                .withHeader(messageBundle.getMessage("removeProcessVariableTaskDialog.header"))
                .withText(messageBundle.getMessage("removeProcessVariableTaskDialog.text"))
                .withActions(new DialogAction(DialogAction.Type.OK)
                                .withIcon(VaadinIcon.TRASH.create())
                                .withText(messages.getMessage("actions.Remove"))
                                .withVariant(ActionVariant.PRIMARY)
                                .withHandler(actionPerformedEvent -> {
                                    variableService.removeVariablesLocal(variableItems);
                                    runtimeVariablesDl.load();
                                    loadAndUpdateVariablesCount();
                                }),
                        new DialogAction(DialogAction.Type.CANCEL))
                .open();
    }

    @Install(to = "runtimeVariablesDl", target = Target.DATA_LOADER)
    protected List<VariableInstanceData> runtimeVariablesDlLoadDelegate(final LoadContext<VariableInstanceData> loadContext) {
        LoadContext.Query query = loadContext.getQuery();
        VariableLoadContext context = new VariableLoadContext()
                .setFilter(variableFilter);

        if (query != null) {
            context.setFirstResult(query.getFirstResult())
                    .setMaxResults(query.getMaxResults())
                    .setSort(query.getSort());
        }

        return variableService.findRuntimeVariables(context);
    }


    @Install(to = "runtimeVariablesPagination", subject = "totalCountDelegate")
    protected Integer runtimeVariablesPaginationTotalCountDelegate(final DataLoadContext dataLoadContext) {
        int runtimeVariablesCount = (int) variableService.getRuntimeVariablesCount(variableFilter);
        updateVariablesTabCaption(runtimeVariablesCount);
        return runtimeVariablesCount;
    }


    @Subscribe("runtimeVariablesGrid")
    public void onRuntimeVariablesGridGridSort(final SortEvent<DataGrid<VariableInstanceData>, GridSortOrder<DataGrid<VariableInstanceData>>> event) {
        runtimeVariablesDl.load();
    }

    @Subscribe(id = "runtimeActivityInstancesDc", target = Target.DATA_CONTAINER)
    public void onRuntimeActivityInstancesDcItemChange(InstanceContainer.ItemChangeEvent<ActivityInstanceTreeItem> event) {
        ActivityInstanceTreeItem treeItem = event.getItem();
        updateExecutionVariableCheckBox(treeItem);
        updateVariableFilter(treeItem, false);

        Tab selectedTab = runtimeTabsheet.getSelectedTab();
        RuntimeTabType runtimeTabType = selectedTab != null
                ? RuntimeTabType.fromId(selectedTab.getId().orElse(null))
                : null;

        variablesReloadRequired = runtimeTabType != RuntimeTabType.VARIABLES;
        switch (runtimeTabType) {
            case null -> {
            }
            case VARIABLES -> runtimeVariablesDl.load();
            case USER_TASKS -> {
                Component tabContent = getTabContent(runtimeTabsheet.getSelectedTab());
                if (tabContent instanceof RuntimeUserTasksTabFragment userTasksFragment) {
                    userTasksFragment.refreshIfChanged(getSelectedActivityInstanceId());
                }
            }
            case JOBS -> {
                Component tabContent = getTabContent(runtimeTabsheet.getSelectedTab());
                if (tabContent instanceof JobsTabFragment jobsTabFragment) {
                    jobsTabFragment.refreshIfChanged(getSelectedActivityId());
                }
            }
            case INCIDENTS -> {
                Component tabContent = getTabContent(runtimeTabsheet.getSelectedTab());
                if (tabContent instanceof RuntimeIncidentsTabFragment incidentsTabFragment) {
                    incidentsTabFragment.refreshIfChanged(getSelectedActivityId());
                }
            }
            case EXTERNAL_TASKS -> {
                Component tabContent = getTabContent(runtimeTabsheet.getSelectedTab());
                if (tabContent instanceof ExternalTasksTabFragment externalTasksTabFragment) {
                    externalTasksTabFragment.refreshIfChanged(getSelectedActivityId());
                }
            }
            default -> {
            }
        }

        loadAndUpdateUserTasksCount();
        loadAndUpdateVariablesCount();
        loadAndUpdateIncidentsCount();
        loadAndUpdateExternalTasksCount();
        loadAndUpdateJobsCount();
    }

    protected void updateExecutionVariableCheckBox(ActivityInstanceTreeItem treeItem) {
        executionVariablesBox.setVisible(isExecutionVariablesAvailable(treeItem));
        executionVariablesCheckbox.clear();
    }

    @Subscribe("executionVariablesCheckbox")
    public void onExecutionVariablesCheckboxComponentValueChange(final ComponentValueChangeEvent<JmixCheckbox, Boolean> event) {
        if (event.isFromClient()) {
            updateVariableFilter(activityInstancesTree.getSingleSelectedItem(), BooleanUtils.isTrue(event.getValue()));

            runtimeVariablesDl.load();
            loadAndUpdateVariablesCount();
        }
    }

    protected void updateVariableFilter(@Nullable ActivityInstanceTreeItem treeItem, boolean loadExecutionVariables) {
        if (treeItem == null) {
            variableFilter.setActivityInstanceId(null);
            variableFilter.setVariableScopeId(null);
            return;
        }

        if (loadExecutionVariables && isExecutionVariablesAvailable(treeItem)) {
            variableFilter.setActivityInstanceId(null);
            variableFilter.setVariableScopeId(treeItem.getScopeExecutionId());
        } else {
            variableFilter.setActivityInstanceId(treeItem.getActivityInstanceId());
            variableFilter.setVariableScopeId(null);
        }
    }

    protected boolean isExecutionVariablesAvailable(@Nullable ActivityInstanceTreeItem treeItem) {
        if (treeItem == null || BooleanUtils.isNotTrue(treeItem.getTransition())) {
            return false;
        }

        // Variables of a transition instance running on the process instance execution are shown for the root item
        String executionId = treeItem.getScopeExecutionId();
        return executionId != null
                && !Strings.CS.equals(executionId, processInstanceDataDc.getItem().getInstanceId());
    }

    protected void loadAndUpdateVariablesCount() {
        if (tabTypes.contains(RuntimeTabType.VARIABLES)) {
            int runtimeVariablesCount = (int) variableService.getRuntimeVariablesCount(variableFilter);

            updateVariablesTabCaption(runtimeVariablesCount);
        }
    }

    protected void loadAndUpdateJobsCount() {
        if (tabTypes.contains(RuntimeTabType.JOBS)) {
            JobFilter jobFilter = metadata.create(JobFilter.class);
            jobFilter.setActivityId(getSelectedActivityId());
            jobFilter.setProcessInstanceId(processInstanceDataDc.getItem().getId());

            long jobsCount = jobService.getCount(jobFilter);
            updateJobsTabCaption(jobsCount);
        }
    }

    protected void loadAndUpdateUserTasksCount() {
        if (tabTypes.contains(RuntimeTabType.USER_TASKS)) {
            UserTaskFilter userTaskFilter = metadata.create(UserTaskFilter.class);
            userTaskFilter.setActivityInstanceId(getSelectedActivityInstanceId());
            userTaskFilter.setProcessInstanceId(processInstanceDataDc.getItem().getId());

            long runtimeTasksCount = userTaskService.getRuntimeTasksCount(userTaskFilter);
            updateUserTasksTabCaption(runtimeTasksCount);
        }
    }

    protected void loadAndUpdateExternalTasksCount() {
        if (tabTypes.contains(RuntimeTabType.EXTERNAL_TASKS)) {
            ExternalTaskFilter filter = metadata.create(ExternalTaskFilter.class);
            filter.setActivityId(getSelectedActivityId());
            filter.setProcessInstanceId(processInstanceDataDc.getItem().getId());

            long tasksCount = externalTaskService.getRunningTasksCount(filter);
            updateExternalTasksTabCaption(tasksCount);
        }
    }

    protected void loadAndUpdateIncidentsCount() {
        if (tabTypes.contains(RuntimeTabType.INCIDENTS)) {
            IncidentFilter filter = metadata.create(IncidentFilter.class);
            filter.setActivityId(getSelectedActivityId());
            filter.setProcessInstanceId(processInstanceDataDc.getItem().getId());

            long runtimeIncidentsCount = incidentService.getRuntimeIncidentCount(filter);
            updateIncidentsTabCaption(runtimeIncidentsCount);
        }
    }

    @Nullable
    protected String getSelectedActivityInstanceId() {
        ActivityInstanceTreeItem item = activityInstancesTree.getSingleSelectedItem();
        return item != null ? item.getActivityInstanceId() : null;
    }

    @Nullable
    protected String getSelectedActivityId() {
        ActivityInstanceTreeItem item = activityInstancesTree.getSingleSelectedItem();
        return item != null ? item.getActivityId() : null;
    }

    protected String getProcessScopeName() {
        ProcessInstanceData processInstanceData = processInstanceDataDc.getItem();
        String processName = StringUtils.defaultIfEmpty(processInstanceData.getProcessDefinitionName(),
                processInstanceData.getProcessDefinitionKey());

        return StringUtils.isNotEmpty(processName)
                ? messageBundle.formatMessage("processInstanceScopeWithName", processName)
                : messageBundle.getMessage("processInstanceScope");
    }

    protected String getVariableScopeColumnText(VariableInstanceData variableInstanceData) {
        String activityInstanceId = variableInstanceData.getActivityInstanceId();
        if (activityInstanceId == null) {
            // Transition activity instance execution has no activity instance id, use execution id instead to show scope
            String executionId = variableInstanceData.getExecutionId();
            if (executionId == null) {
                return "";
            }

            ActivityInstanceTreeItem transitionItem = findTransitionInstance(executionId);
            String executionLabel = transitionItem != null ? getActivityLabel(transitionItem, "%s: %s") : executionId;

            return messageBundle.formatMessage("executionScope", executionLabel);
        }

        ActivityInstanceTreeItem item = findActivityInstance(activityInstanceId);

        return item != null ? getActivityInstanceScopeName(item) : activityInstanceId;
    }

    protected String getActivityInstanceScopeName(ActivityInstanceTreeItem item) {
        // The root activity instance is not a BPMN element, so it is labeled as the process instance itself.
        if (item.getParentActivityInstance() == null) {
            return getProcessScopeName();
        }

        return getActivityLabel(item, "%s (%s)");
    }

    protected String getActivityLabel(ActivityInstanceTreeItem item, String typeAndIdFormat) {
        String activityName = item.getActivityName();
        if (StringUtils.isNotEmpty(activityName)) {
            return activityName;
        }

        String activityType = item.getActivityType();

        return StringUtils.isNotEmpty(activityType)
                ? String.format(typeAndIdFormat, activityType, item.getActivityId())
                : item.getActivityId();
    }

    @Nullable
    protected ActivityInstanceTreeItem findTransitionInstance(String executionId) {
        return runtimeActivityInstancesDc.getItems()
                .stream()
                .filter(item -> BooleanUtils.isTrue(item.getTransition())
                        && Strings.CS.equals(item.getScopeExecutionId(), executionId))
                .findAny()
                .orElse(null);
    }

    @Nullable
    protected ActivityInstanceTreeItem findActivityInstance(String activityInstanceId) {
        return runtimeActivityInstancesDc.getItems()
                .stream()
                .filter(item -> Strings.CS.equals(item.getActivityInstanceId(), activityInstanceId))
                .findAny()
                .orElse(null);
    }

    protected void setVariablesDefaultSort() {
        List<GridSortOrder<VariableInstanceData>> gridSortOrders = Collections.singletonList(new GridSortOrder<>(runtimeVariablesGrid.getColumnByKey("name"),
                SortDirection.ASCENDING));
        runtimeVariablesGrid.sort(gridSortOrders);
    }

    protected void initUserTasksTab(int idx) {
        Tab userTasksTab = createTab(USER_TASKS_TAB_ID, "tasksTabCaption", VaadinIcon.USER_CARD);
        runtimeTabsheet.add(userTasksTab, componentHelper.createLazyTabContent(this::createUserTasksFragment),
                idx);
    }

    protected void initJobsTab(int idx) {
        Tab jobsTab = createTab(JOBS_TAB_ID, "jobsTabCaption", VaadinIcon.COGS);
        runtimeTabsheet.add(jobsTab, componentHelper.createLazyTabContent(() ->
                fragments.create(getParentController(), JobsTabFragment.class)), idx);
    }

    protected void initExternalTasksTab(int idx) {
        Tab externalTasksTab = createTab(EXTERNAL_TASKS_TAB_ID, "externalTasksTabCaption", VaadinIcon.CLUSTER);
        runtimeTabsheet.add(externalTasksTab, componentHelper.createLazyTabContent(() ->
                fragments.create(getParentController(), ExternalTasksTabFragment.class)), idx);
    }

    protected void updateUserTasksTabCaption(long userTasksCount) {
        int tabIndex = tabTypes.indexOf(RuntimeTabType.USER_TASKS);
        if (tabIndex != -1) {
            updateTabCaption(tabIndex, "tasksTabCaption", userTasksCount, VaadinIcon.USER_CARD);
        }
    }

    protected void updateExternalTasksTabCaption(long externalTaskCount) {
        int tabIndex = tabTypes.indexOf(RuntimeTabType.EXTERNAL_TASKS);
        if (tabIndex != -1) {
            updateTabCaption(tabIndex, "externalTasksTabCaption", externalTaskCount, VaadinIcon.CLUSTER);
        }
    }

    protected void updateIncidentsTabCaption(long incidentCount) {
        int tabIndex = tabTypes.indexOf(RuntimeTabType.INCIDENTS);
        if (tabIndex != -1) {
            updateTabCaption(tabIndex, "incidentsTabCaption", incidentCount, VaadinIcon.WARNING);
        }
    }

    protected void updateJobsTabCaption(long jobsCount) {
        int tabIndex = tabTypes.indexOf(RuntimeTabType.JOBS);
        if (tabIndex != -1) {
            updateTabCaption(tabIndex, "jobsTabCaption", jobsCount, VaadinIcon.COGS);
        }
    }

    protected void updateVariablesTabCaption(int runtimeVariablesCount) {
        int tabIndex = tabTypes.indexOf(RuntimeTabType.VARIABLES);
        if (tabIndex != -1) {
            updateTabCaption(tabIndex, "variablesTabCaption", runtimeVariablesCount, VaadinIcon.CURLY_BRACKETS);
        }
    }


    protected Component createUserTasksFragment() {
        RuntimeUserTasksTabFragment userTasksFragment = fragments.create(getParentController(), RuntimeUserTasksTabFragment.class);
        userTasksFragment.setSelectedActivityInstanceId(getSelectedActivityInstanceId());

        return userTasksFragment;
    }

    protected Component createIncidentsFragment() {
        RuntimeIncidentsTabFragment incidentsTabFragment = fragments.create(getParentController(), RuntimeIncidentsTabFragment.class);
        incidentsTabFragment.setSelectedActivityId(getSelectedActivityId());

        return incidentsTabFragment;
    }

    @Nullable
    protected String getVariableValueColumnText(VariableInstanceData variableInstance) {
        return variableValueFormatter.format(variableInstance.getType(), variableInstance.getValue());
    }

    protected void updateTabCaption(int tabIndex, String messageKey, long count, VaadinIcon icon) {
        runtimeTabsheet.getTabAt(tabIndex).setLabel(messageBundle.formatMessage(messageKey, count));
        runtimeTabsheet.getTabAt(tabIndex).addComponentAsFirst(icon.create());
    }

    protected Tab createTab(String id, String messageKey, VaadinIcon icon) {
        Tab tab = uiComponents.create(Tab.class);
        tab.setId(id);
        tab.setLabel(messageBundle.formatMessage(messageKey, 0));
        tab.addComponentAsFirst(icon.create());
        return tab;
    }

    @Nullable
    protected Component getTabContent(Tab tab) {
        Component contentByTab = runtimeTabsheet.getContentByTab(tab);
        if (contentByTab instanceof LazyTabContent lazyTabContent) {
            return lazyTabContent.getContent();
        }
        return contentByTab != null
                ? contentByTab.getChildren()
                .findFirst()
                .orElse(null)
                : null;
    }

}
