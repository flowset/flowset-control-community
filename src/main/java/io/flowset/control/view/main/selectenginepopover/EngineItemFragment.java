package io.flowset.control.view.main.selectenginepopover;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.UiProperties;
import io.flowset.control.service.engine.EngineTimeResult;
import io.flowset.control.service.engine.EngineTimeService;
import io.flowset.control.view.bpmengine.EngineEnvironmentBadgeFragment;
import io.jmix.core.Messages;
import io.jmix.flowui.asynctask.UiAsyncTasks;
import io.jmix.flowui.fragment.FragmentDescriptor;
import io.jmix.flowui.fragmentrenderer.FragmentRenderer;
import io.jmix.flowui.fragmentrenderer.RendererItemContainer;
import io.jmix.flowui.view.ViewComponent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.TimeUnit;

@Slf4j
@FragmentDescriptor("engine-item-fragment.xml")
@RendererItemContainer("bpmEngineDc")
public class EngineItemFragment extends FragmentRenderer<HorizontalLayout, BpmEngine> {

    @ViewComponent
    protected EngineEnvironmentBadgeFragment envField;
    @Autowired
    protected Messages messages;
    @Autowired
    protected EngineTimeService engineTimeService;
    @ViewComponent
    protected Span engineName;
    @ViewComponent
    protected Span engineTime;

    @Autowired
    protected UiProperties uiProperties;
    @Autowired
    protected UiAsyncTasks uiAsyncTasks;

    @Override
    public void setItem(BpmEngine item) {
        super.setItem(item);

        String engineNameValue = "%s (%s)".formatted(item.getName(), messages.getMessage(item.getType()));
        engineName.setText(engineNameValue);

        uiAsyncTasks.supplierConfigurer(() -> engineTimeService.getEngineTimeView(item.getId()))
                .withTimeout(uiProperties.getEngineTimeLoadTimeoutSec(), TimeUnit.SECONDS)
                .withResultHandler(result -> {
                    String text = switch (result) {
                        case EngineTimeResult.Available available -> available.time().serverTime();
                        case EngineTimeResult.Unavailable unavailable -> messages.getMessage("engineTime.unavailable");
                        case EngineTimeResult.NotSupported notSupported -> messages.getMessage("engineTime.notSupported");
                        case EngineTimeResult.Unknown unknown -> null;
                    };
                    engineTime.setVisible(text != null);
                    if (text != null) {
                        engineTime.setText(text);
                    }
                })
                .withExceptionHandler(throwable -> {
                    log.error("Error occurs on engine fragment engine time loading", throwable);
                    engineTime.setVisible(false);
                })
                .supplyAsync();

        envField.setItem(item);
    }
}