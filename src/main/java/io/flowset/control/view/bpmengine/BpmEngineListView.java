/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.view.bpmengine;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.theme.lumo.LumoUtility;
import com.vaadin.flow.router.Route;
import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.service.engine.EngineTimeService;
import io.flowset.control.service.engine.EngineTimeResult;
import io.jmix.core.Messages;
import io.jmix.flowui.Fragments;
import io.jmix.flowui.UiComponents;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

@Route(value = "bpm/engines", layout = DefaultMainViewParent.class)
@ViewController(id = "BpmEngine.list")
@ViewDescriptor(path = "bpm-engine-list-view.xml")
@LookupComponent("bpmEnginesDataGrid")
@DialogMode(width = "64em")
public class BpmEngineListView extends StandardListView<BpmEngine> {
    @Autowired
    protected UiComponents uiComponents;
    @Autowired
    protected ViewNavigators viewNavigators;
    @Autowired
    protected EngineTimeService engineTimeService;
    @Autowired
    protected Messages messages;
    @ViewComponent
    protected DataGrid<BpmEngine> bpmEnginesDataGrid;
    @ViewComponent
    protected MessageBundle messageBundle;
    @ViewComponent
    protected CollectionLoader<BpmEngine> bpmEnginesDl;
    @Autowired
    protected Fragments fragments;

    @Supply(to = "bpmEnginesDataGrid.actions", subject = "renderer")
    protected Renderer<BpmEngine> bpmEnginesDataGridActionsRenderer() {
        return new ComponentRenderer<>(engine -> {
            BpmEngineListActionsFragment bpmEngineListActionsFragment = fragments.create(this, BpmEngineListActionsFragment.class);
            bpmEngineListActionsFragment.setItem(engine);
            bpmEngineListActionsFragment.setSourceDataGrid(bpmEnginesDataGrid);

            return bpmEngineListActionsFragment;
        });
    }

    @Supply(to = "bpmEnginesDataGrid.engineTime", subject = "renderer")
    protected Renderer<BpmEngine> bpmEnginesDataGridEngineTimeRenderer() {
        return new ComponentRenderer<>(bpmEngine -> {
            Span span = uiComponents.create(Span.class);
            switch (engineTimeService.getEngineTimeView(bpmEngine.getId())) {
                case EngineTimeResult.Available available -> span.setText(available.time().serverTime());
                case EngineTimeResult.Unavailable unavailable -> {
                    span.setText(messages.getMessage("engineTime.unavailable"));
                    span.addClassNames(LumoUtility.TextColor.SECONDARY);
                }
                case EngineTimeResult.NotSupported notSupported -> {
                    span.setText(messages.getMessage("engineTime.notSupported"));
                    span.addClassNames(LumoUtility.TextColor.SECONDARY);
                }
                case EngineTimeResult.Unknown unknown -> {
                }
            }
            return span;
        });
    }
}