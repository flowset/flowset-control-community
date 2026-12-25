/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.view.dashboard;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import io.flowset.control.entity.ProcessExecutionGraphEntry;
import io.flowset.control.entity.dashboard.ProcessDefinitionStatistics;
import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.entity.engine.EngineType;
import io.flowset.control.property.UiProperties;
import io.flowset.control.service.dashboard.DashboardService;
import io.flowset.control.service.engine.EngineService;
import io.flowset.control.service.engine.EngineTimeResult;
import io.flowset.control.service.engine.EngineTimeService;
import io.flowset.control.service.engine.EngineTimeView;
import io.flowset.control.service.engine.EngineUiService;
import io.flowset.control.view.bpmengine.BpmEngineDetailView;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.DialogWindows;
import io.jmix.flowui.asynctask.UiAsyncTasks;
import io.jmix.flowui.fragment.Fragment;
import io.jmix.flowui.fragment.FragmentDescriptor;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardOutcome;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static io.jmix.flowui.component.UiComponentUtils.getCurrentView;

@Slf4j
@FragmentDescriptor("dashboard-fragment.xml")
public class DashboardFragment extends Fragment<VerticalLayout> {

    protected static final String ENGINE_TIME_LOADING_TEXT = "…";
    protected static final String ENGINE_TIME_UNAVAILABLE_TEXT = "—";
    @ViewComponent
    protected H3 welcomeMessage;
    @ViewComponent
    protected MessageBundle messageBundle;
    @Autowired
    protected CurrentAuthentication currentAuthentication;

    @Autowired
    protected DialogWindows dialogWindows;

    @Autowired
    protected EngineService engineService;
    @Autowired
    protected EngineTimeService engineTimeService;
    @Autowired
    protected Messages messages;
    @ViewComponent
    protected Div dashboardContainer;
    @ViewComponent
    protected Div noEnginesContainer;
    @ViewComponent
    protected InstanceContainer<BpmEngine> selectedEngineDc;

    @ViewComponent
    protected DeployedProcessesStatisticsCardFragment deployedProcessesCard;
    @ViewComponent
    protected ProcessInstanceStatisticsCardFragment processInstancesCard;
    @ViewComponent
    protected UserTaskStatisticsCardFragment userTasksCard;
    @ViewComponent
    protected RecentActivityCardFragment recentActivityCard;
    @ViewComponent
    protected RunningInstancesAndIncidentsFragment runningInstancesAndIncidentsCard;
    @Autowired
    protected UiAsyncTasks uiAsyncTasks;
    @Autowired
    protected DashboardService dashboardService;
    @Autowired
    protected UiProperties uiProperties;
    @Autowired
    protected EngineUiService engineUiService;
    @ViewComponent
    protected HorizontalLayout urlTextBox;
    @ViewComponent
    protected Span urlText;
    @ViewComponent
    protected Span timeLabel;
    @ViewComponent
    protected Span timeText;
    @ViewComponent
    protected Icon timeHelpIcon;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        welcomeMessage.setText(messageBundle.formatMessage("welcomeMessage", currentAuthentication.getUser().getUsername()));
        updateDashboard();
    }

    public void updateDashboard() {
        boolean engineExists = engineService.engineExists();
        if (!engineExists) {
            noEnginesContainer.setVisible(true);
            dashboardContainer.setVisible(false);
        } else {
            noEnginesContainer.setVisible(false);
            dashboardContainer.setVisible(true);

            updateDashboardCards();
            updateDashboardHeader();
        }
    }

    protected void updateDashboardCards() {
        updateCardsByEngineType();

        deployedProcessesCard.setLoading();
        processInstancesCard.setLoading();
        userTasksCard.setLoading();
        runningInstancesAndIncidentsCard.setLoading();
        recentActivityCard.setLoading();

        uiAsyncTasks.supplierConfigurer(() -> loadDashboardData(selectedEngineDc.getItemOrNull()))
                .withTimeout(uiProperties.getDashboardLoadTimeoutSec(), TimeUnit.SECONDS)
                .withResultHandler(dashboardData -> {
                    deployedProcessesCard.refresh(dashboardData.getProcessCount());
                    processInstancesCard.refresh(dashboardData.getRunningInstanceCount(), dashboardData.getSuspendedInstanceCount());
                    userTasksCard.refresh(dashboardData.getUserTasksCount());
                    recentActivityCard.refresh(dashboardData.getRecentActivity());
                    runningInstancesAndIncidentsCard.refresh(dashboardData.getProcessDefinitionStatistics());
                })
                .withExceptionHandler(throwable -> {
                    log.error("Error occurs on dashboard data loading", throwable);

                    deployedProcessesCard.refresh(0);
                    processInstancesCard.refresh(0, 0);
                    userTasksCard.refresh(0);
                    recentActivityCard.refresh(List.of());
                    runningInstancesAndIncidentsCard.refresh(List.of());
                })
                .supplyAsync();

    }

    protected void updateCardsByEngineType() {
        BpmEngine selectedEngine = selectedEngineDc.getItemOrNull();
        EngineType selectedEngineType = selectedEngine != null ? selectedEngine.getType() : null;

        boolean camunda7Selected = selectedEngineType == null || selectedEngineType.isCamunda7Compatible();
        runningInstancesAndIncidentsCard.setVisible(camunda7Selected);
    }

    public void setLoading() {
        deployedProcessesCard.setLoading();
        processInstancesCard.setLoading();
        userTasksCard.setLoading();
        runningInstancesAndIncidentsCard.setLoading();
        recentActivityCard.setLoading();
    }

    protected void updateDashboardHeader() {
        BpmEngine selectedEngine = selectedEngineDc.getItemOrNull();
        if (selectedEngine != null) {
            urlTextBox.setVisible(true);
            urlText.setText(selectedEngine.getBaseUrl());

            showEngineTimeLoading();

            uiAsyncTasks.supplierConfigurer(() -> engineTimeService.getEngineTimeView(selectedEngine.getId()))
                    .withTimeout(uiProperties.getEngineTimeLoadTimeoutSec(), TimeUnit.SECONDS)
                    .withResultHandler(result -> {
                        switch (result) {
                            case EngineTimeResult.Available available -> showEngineTime(available.time());
                            case EngineTimeResult.Unavailable unavailable ->
                                    setEngineTimeText(messages.getMessage("engineTime.unavailable"), null);
                            case EngineTimeResult.NotSupported notSupported ->
                                    setEngineTimeText(messages.getMessage("engineTime.notSupported"), null);
                            case EngineTimeResult.Unknown unknown -> showEngineTimeUnavailable();
                        }
                    })
                    .withExceptionHandler(throwable -> {
                        log.error("Error occurs on dashboard engine time loading", throwable);
                        showEngineTimeUnavailable();
                    })
                    .supplyAsync();
        } else {
            urlTextBox.setVisible(false);
        }
    }

    protected void showEngineTimeLoading() {
        setEngineTimeText(ENGINE_TIME_LOADING_TEXT, null);
    }

    protected void showEngineTime(EngineTimeView engineTime) {
        String tooltip = messages.getMessage("engineTime.serverTime").formatted(engineTime.serverTime());
        setEngineTimeText(engineTime.userTime(), tooltip);
    }

    protected void showEngineTimeUnavailable() {
        setEngineTimeText(ENGINE_TIME_UNAVAILABLE_TEXT, null);
    }

    protected void setEngineTimeText(String text, @Nullable String tooltip) {
        timeLabel.setVisible(true);
        timeText.setVisible(true);
        timeText.setText(text);

        // The tooltip contains the current engine server time, so it is set at runtime
        timeHelpIcon.setVisible(tooltip != null);
        timeHelpIcon.setTooltipText(tooltip);
    }

    @Subscribe("createBpmEngineAction")
    public void onCreateBpmEngineAction(final ActionPerformedEvent event) {
        dialogWindows.detail(getCurrentView(), BpmEngine.class)
                .newEntity()
                .withAfterCloseListener(closeEvent -> {
                    if (closeEvent.closedWith(StandardOutcome.SAVE)) {
                        BpmEngineDetailView detailView = (BpmEngineDetailView) closeEvent.getView();
                        BpmEngine createdEngine = detailView.getEditedEntity();
                        engineUiService.selectEngine(createdEngine);
                    }
                })
                .open();
    }

    @Subscribe(id = "refreshBtn", subject = "clickListener")
    public void onRefreshBtnClick(final ClickEvent<JmixButton> event) {
        updateDashboard();
    }

    protected DashboardData loadDashboardData(BpmEngine engine) {
        DashboardData dashboardData = new DashboardData();

        if (engine == null) {
            return dashboardData;
        }

        BpmEngine persistedEngined = engineService.findEngineByUuid(engine.getId());

        long deployedProcessesCount = dashboardService.getDeployedProcessesCount(persistedEngined);
        dashboardData.setProcessCount(deployedProcessesCount);

        long runningProcessCount = dashboardService.getRunningProcessCount(persistedEngined);
        dashboardData.setRunningInstanceCount(runningProcessCount);

        long suspendedProcessCount = dashboardService.getSuspendedProcessCount(persistedEngined);
        dashboardData.setSuspendedInstanceCount(suspendedProcessCount);

        List<ProcessDefinitionStatistics> processStatistics = dashboardService.getProcessDefinitionStatistics(persistedEngined);
        dashboardData.setProcessDefinitionStatistics(processStatistics);

        long userTasksCount = dashboardService.getUserTasksCount(persistedEngined);
        dashboardData.setUserTasksCount(userTasksCount);

        List<ProcessExecutionGraphEntry> recentActivity = dashboardService.getRecentActivityStatistics(persistedEngined);
        dashboardData.setRecentActivity(recentActivity);

        return dashboardData;
    }


    @Getter
    @Setter
    protected static class DashboardData {
        private long processCount;
        private long runningInstanceCount;
        private long suspendedInstanceCount;
        private long userTasksCount;
        private List<ProcessExecutionGraphEntry> recentActivity = new ArrayList<>();
        private List<ProcessDefinitionStatistics> processDefinitionStatistics = new ArrayList<>();
    }
}