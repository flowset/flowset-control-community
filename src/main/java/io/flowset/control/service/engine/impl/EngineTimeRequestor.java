/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineConnectionCheckProperties;
import io.flowset.control.service.engine.EngineConnectionProvider;
import io.flowset.control.service.engine.EngineOperationServiceProvider;
import io.flowset.control.service.engine.EngineTimeSource;
import io.flowset.control.service.engine.auth.EngineAuthenticator;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;

/**
 * Internal bean that obtains the time of a BPM engine: makes the request of the {@link EngineTimeSource} of the
 * engine and registers the result in {@link EngineTimeResolver}. An engine without a source of time is registered
 * there as not supported.
 * <p>
 * The request is prepared, with the authentication of the engine, before the registration, so that the measured
 * round trip time covers exactly one request to the engine: it is not retried and the response body is not read.
 *
 * @see EngineConnectionProvider#getTimeSource(BpmEngine)
 */
@Component("control_EngineTimeRequestor")
public class EngineTimeRequestor {

    protected final EngineOperationServiceProvider engineOperationServiceProvider;
    protected final EngineAuthenticator engineAuthenticator;
    protected final EngineTimeResolver engineTimeResolver;
    protected final RestTemplate restTemplate;

    public EngineTimeRequestor(EngineOperationServiceProvider engineOperationServiceProvider,
                               EngineAuthenticator engineAuthenticator,
                               EngineTimeResolver engineTimeResolver,
                               EngineConnectionCheckProperties connectionCheckProperties) {
        this.engineOperationServiceProvider = engineOperationServiceProvider;
        this.engineAuthenticator = engineAuthenticator;
        this.engineTimeResolver = engineTimeResolver;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectionCheckProperties.getConnectTimeout());
        requestFactory.setReadTimeout(connectionCheckProperties.getReadTimeout());
        this.restTemplate = new RestTemplate(requestFactory);
    }

    /**
     * Checks if the time of the engine can be obtained at all, i.e. the connection provider of the engine type has
     * a source of time. The engine is not called.
     *
     * @param engine engine
     * @return true if the type of the engine has a source of time
     */
    public boolean isSupported(BpmEngine engine) {
        return getTimeSource(engine) != null;
    }

    /**
     * Requests the engine for its time and registers the time, or the failure of the request, for the engine.
     * The engine that is not supported, see {@link #isSupported(BpmEngine)}, is not requested: it is registered as
     * not supported, so that it is neither loaded nor checked again until it is invalidated.
     *
     * @param engine the engine to get the time of
     * @throws RuntimeException if the engine is not available or responds with an error
     */
    public void requestEngineTime(BpmEngine engine) {
        EngineTimeSource source = getTimeSource(engine);
        if (source == null) {
            engineTimeResolver.registerUnsupported(engine.getId());
            return;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        engineAuthenticator.applyAuthentication(engine, headers);
        String url = engine.getBaseUrl() + source.getPath();
        HttpEntity<Void> request = new HttpEntity<>(headers);

        engineTimeResolver.registerEngineTime(engine.getId(),
                () -> restTemplate.exchange(url, HttpMethod.GET, request, Void.class));
    }

    @Nullable
    protected EngineTimeSource getTimeSource(BpmEngine engine) {
        return engineOperationServiceProvider.getConnectionProvider(engine.getType()).getTimeSource(engine);
    }
}
