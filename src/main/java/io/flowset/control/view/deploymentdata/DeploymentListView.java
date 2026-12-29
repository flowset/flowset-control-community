package io.flowset.control.view.deploymentdata;

import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.event.SortEvent;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.theme.lumo.LumoUtility;
import io.flowset.control.action.deployment.BulkDeleteDeploymentAction;
import io.flowset.control.facet.urlqueryparameters.DeploymentListQueryParamBinder;
import io.flowset.control.view.AbstractListViewWithDelayedLoad;
import io.jmix.core.DataLoadContext;
import io.jmix.core.LoadContext;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.core.Metadata;
import io.jmix.flowui.component.ComponentContainer;
import io.jmix.flowui.component.formlayout.JmixFormLayout;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.pagination.SimplePagination;
import io.jmix.flowui.facet.UrlQueryParametersFacet;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.*;
import io.flowset.control.entity.deployment.DeploymentData;
import io.flowset.control.entity.filter.DeploymentFilter;
import io.flowset.control.service.deployment.DeploymentLoadContext;
import io.flowset.control.service.deployment.DeploymentService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

@Route(value = "bpm/deployments", layout = DefaultMainViewParent.class)
@ViewController(id = "bpm_Deployment.list")
@ViewDescriptor(path = "deployment-list-view.xml")
public class DeploymentListView extends AbstractListViewWithDelayedLoad<DeploymentData> {

    @ViewComponent
    protected UrlQueryParametersFacet urlQueryParameters;
    @Autowired
    protected DeploymentService deploymentService;
    @Autowired
    protected EngineDateTimeConverter engineDateTimeConverter;
    @Autowired
    protected Metadata metadata;

    @ViewComponent
    protected InstanceContainer<DeploymentFilter> deploymentFilterDc;
    @ViewComponent
    protected CollectionLoader<DeploymentData> deploymentDatasDl;
    @ViewComponent
    protected JmixFormLayout filterFormLayout;
    @ViewComponent
    protected HorizontalLayout filterPanel;
    @ViewComponent
    protected DataGrid<DeploymentData> deploymentsDataGrid;
    @ViewComponent("deploymentsDataGrid.bulkRemove")
    protected BulkDeleteDeploymentAction bulkRemove;
    @ViewComponent
    protected SimplePagination pagination;
    private DeploymentListQueryParamBinder queryParamBinder;

    @Subscribe
    public void onInit(final InitEvent event) {
        addClassNames(LumoUtility.Padding.Top.SMALL);
        initFilterFormStyles();
        initFilter();
        setDefaultSort();

        registerQueryParamBinders();

        addFilterValueChangeListeners(filterFormLayout);
        bulkRemove.setAfterSaveHandler(this::startLoadData);
    }

    protected void setDefaultSort() {
        deploymentsDataGrid.sort(List.of(
                new GridSortOrder<>(deploymentsDataGrid.getColumnByKey("deploymentTime"), SortDirection.DESCENDING)));
    }

    @Subscribe("applyFilter")
    public void onApplyFilter(ActionPerformedEvent event) {
        startLoadData();
    }

    @Subscribe(id = "clearBtn", subject = "clickListener")
    public void onClearBtnClick(final ClickEvent<JmixButton> event) {
        DeploymentFilter filter = deploymentFilterDc.getItem();

        filter.setNameLike(null);
        filter.setDeploymentAfter(null);
        filter.setDeploymentBefore(null);

        queryParamBinder.resetParameters();
        startLoadData();
    }

    protected void initFilterFormStyles() {
        filterFormLayout.getOwnComponents().forEach(component -> component.addClassName(LumoUtility.Padding.Top.XSMALL));
        filterPanel.addClassNames(LumoUtility.Padding.Top.XSMALL, LumoUtility.Padding.Left.MEDIUM,
                LumoUtility.Padding.Bottom.XSMALL, LumoUtility.Padding.Right.MEDIUM,
                LumoUtility.Border.ALL, LumoUtility.BorderRadius.LARGE, LumoUtility.BorderColor.CONTRAST_20);
    }

    protected void initFilter() {
        DeploymentFilter filter = metadata.create(DeploymentFilter.class);
        deploymentFilterDc.setItem(filter);
    }

    @Install(to = "deploymentDatasDl", target = Target.DATA_LOADER)
    protected List<DeploymentData> deploymentDatasDlLoadDelegate(LoadContext<DeploymentData> loadContext) {
        LoadContext.Query query = loadContext.getQuery();
        DeploymentFilter filter = deploymentFilterDc.getItemOrNull();

        DeploymentLoadContext context = new DeploymentLoadContext().setFilter(filter);
        if (query != null) {
            context.setFirstResult(query.getFirstResult())
                    .setMaxResults(query.getMaxResults())
                    .setSort(query.getSort());
        }

        return loadItemsWithStateHandling(() -> deploymentService.findAll(context));
    }

    @Override
    protected void loadData() {
        deploymentDatasDl.load();
    }

    @Subscribe("deploymentsDataGrid")
    public void onDeploymentsDataGridSort(final SortEvent<DataGrid<DeploymentData>, GridSortOrder<DataGrid<DeploymentData>>> event) {
        if (event.isFromClient()) {
            startLoadData();
        }
    }

    @Subscribe("deploymentsDataGrid.refresh")
    public void onDeploymentsDataGridRefresh(final ActionPerformedEvent event) {
        startLoadData();
    }

    @Install(to = "pagination", subject = "totalCountDelegate")
    private Integer paginationTotalCountDelegate(final DataLoadContext dataLoadContext) {
        DeploymentFilter filter = deploymentFilterDc.getItemOrNull();
        return (int) deploymentService.getCount(filter);
    }

    protected void registerQueryParamBinders() {
        queryParamBinder = new DeploymentListQueryParamBinder(deploymentFilterDc, this::startLoadData, filterFormLayout,
                engineDateTimeConverter);
        urlQueryParameters.registerBinder(queryParamBinder);
        registerPaginationParameterBinder(pagination);
    }

    protected void addFilterValueChangeListeners(ComponentContainer componentContainer) {
        for (Component component : componentContainer.getOwnComponents()) {
            if (component instanceof HasValue<?, ?> hasValue) {
                hasValue.addValueChangeListener(valueChangeEvent -> {
                    if (valueChangeEvent.isFromClient()) {
                        startLoadData();
                    }
                });
            }
        }
    }
}
