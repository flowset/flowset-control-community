/*
 * Copyright (c) Haulmont 2024. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineConnectionCheckProperties;
import io.flowset.control.property.EngineProperties;
import io.flowset.control.service.engine.EngineConnectionProvider;
import io.flowset.control.service.engine.EngineOperationServiceProvider;
import io.flowset.control.service.engine.EngineService;
import io.flowset.control.service.engine.ZoneOffsetSource;
import io.flowset.control.service.engine.auth.EngineAuthenticator;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves the time zone offset of the BPM engine server.
 * <p>
 * The engine REST API has no method returning the engine time zone, but it serializes dates with the offset of
 * the engine JVM (e.g. {@code 2026-10-06T16:40:13.533+0400} in Camunda 7). The offset is taken from the requests of
 * {@link EngineConnectionProvider#getZoneOffsetSources(BpmEngine)} of the engine type, e.g. for Camunda 7 from
 * the latest deployment or, if there are no deployments, from the latest historic process instance. Each source
 * declares the format of its dates.
 * <p>
 * Limitations: the engine must contain at least one record the sources return; only the offset is known,
 * not the zone name; the offset is the one valid at the date of the record (daylight saving time may differ);
 * an engine of unknown type has no offset.
 * <p>
 * An engine whose type has no sources of the offset is cached as not supported. Such a record does not expire:
 * the engine is neither loaded nor requested again until the record is removed by {@link #invalidate(UUID)},
 * e.g. when the engine settings, including its type, are changed.
 */
@Slf4j
@Component("control_EngineZoneOffsetResolver")
public class EngineZoneOffsetResolver {

    protected final ConcurrentMap<UUID, ZoneOffsetRecord> records = new ConcurrentHashMap<>();

    protected final EngineService engineService;
    protected final EngineAuthenticator engineAuthenticator;
    protected final EngineProperties engineProperties;
    protected final EngineOperationServiceProvider engineOperationServiceProvider;
    protected final EngineTimeResolver engineTimeResolver;
    protected final RestTemplate restTemplate;

    public EngineZoneOffsetResolver(EngineService engineService,
                                    EngineAuthenticator engineAuthenticator,
                                    EngineProperties engineProperties,
                                    EngineConnectionCheckProperties connectionCheckProperties,
                                    EngineOperationServiceProvider engineOperationServiceProvider,
                                    EngineTimeResolver engineTimeResolver) {
        this.engineService = engineService;
        this.engineAuthenticator = engineAuthenticator;
        this.engineProperties = engineProperties;
        this.engineOperationServiceProvider = engineOperationServiceProvider;
        this.engineTimeResolver = engineTimeResolver;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectionCheckProperties.getConnectTimeout());
        requestFactory.setReadTimeout(connectionCheckProperties.getReadTimeout());
        this.restTemplate = new RestTemplate(requestFactory);
    }

    /**
     * Returns the time zone offset of the engine server. The offset is cached for
     * {@link EngineProperties#getZoneOffsetLifetimeInMillis()}. An unknown offset is cached too, but only for
     * {@link EngineProperties#getUnknownZoneOffsetLifetimeInMillis()}: the engine could be temporarily unavailable
     * or have no data yet, so it is requested again sooner.
     * <p>
     * An engine marked by {@link EngineTimeResolver} as unavailable is not requested at all: the offset is empty
     * and nothing is cached, so the offset is resolved as soon as the engine responds again.
     *
     * @param engineId engine id
     * @return offset of the engine server or empty if it cannot be determined
     */
    public Optional<ZoneOffset> getZoneOffset(UUID engineId) {
        long now = System.currentTimeMillis();
        ZoneOffsetRecord record = records.get(engineId);
        if (record == null || !record.isActualAt(now)) {
            record = resolveRecord(engineId, now);
            if (record == null) {
                return Optional.empty();
            }
            records.put(engineId, record);
        }

        return record instanceof OffsetRecord offsetRecord ? Optional.of(offsetRecord.offset()) : Optional.empty();
    }

    /**
     * Checks if the engine is stored as the one whose offset cannot be obtained at all: the type of the engine has
     * no sources of the offset. Only the cached record is read.
     *
     * @param engineId engine id
     * @return true if the engine is cached as not supported; false otherwise, including the engine that is not
     * requested yet
     */
    public boolean isStoredUnsupported(UUID engineId) {
        return records.get(engineId) instanceof UnsupportedRecord;
    }

    /**
     * Removes the cached offset of the engine, e.g. when the engine settings are changed.
     *
     * @param engineId engine id
     */
    public void invalidate(UUID engineId) {
        records.remove(engineId);
    }

    protected ZoneOffsetRecord createRecord(@Nullable ZoneOffset offset, long recordedTime) {
        if (offset == null) {
            return new UnknownOffsetRecord(recordedTime, engineProperties.getUnknownZoneOffsetLifetimeInMillis());
        }
        return new OffsetRecord(offset, recordedTime, engineProperties.getZoneOffsetLifetimeInMillis());
    }

    /**
     * Resolves the record to cache for the engine.
     *
     * @return the record or {@code null} if nothing should be cached: the engine is marked as unavailable, so it is
     * not requested now
     */
    @Nullable
    protected ZoneOffsetRecord resolveRecord(UUID engineId, long now) {
        BpmEngine engine = engineService.findEngineByUuid(engineId);
        if (engine == null) {
            return createRecord(null, now);
        }

        EngineConnectionProvider connectionProvider = engineOperationServiceProvider.getConnectionProvider(engine.getType());
        List<ZoneOffsetSource> sources = connectionProvider.getZoneOffsetSources(engine);
        if (sources.isEmpty()) {
            return new UnsupportedRecord();
        }
        if (engineTimeResolver.isUnavailable(engineId)) {
            return null;
        }
        return createRecord(resolveZoneOffset(engine, sources), now);
    }

    @Nullable
    protected ZoneOffset resolveZoneOffset(BpmEngine engine, List<ZoneOffsetSource> sources) {
        for (ZoneOffsetSource source : sources) {
            try {
                String body = requestEngine(engine, source.getPath());
                ZoneOffset offset = extractOffset(body, source);
                if (offset != null) {
                    return offset;
                }
            } catch (ResourceAccessException e) {
                // The engine does not respond, so the other sources would only wait for the timeout again.
                log.debug("Unable to get zone offset of engine '{}', the engine is not available: {}",
                        engine.getBaseUrl(), e.getMessage());
                return null;
            } catch (Exception e) {
                log.debug("Unable to get zone offset of engine '{}' from '{}': {}", engine.getBaseUrl(), source.getPath(),
                        e.getMessage());
            }
        }
        return null;
    }

    protected String requestEngine(BpmEngine engine, String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        engineAuthenticator.applyAuthentication(engine, headers);

        ResponseEntity<String> response = restTemplate.exchange(engine.getBaseUrl() + path, HttpMethod.GET,
                new HttpEntity<>(headers), String.class);
        return response.getBody();
    }

    /**
     * Extracts the zone offset from the first value of the source date field in a JSON response, parsed with the
     * source date format, e.g. {@code "deploymentTime":"2026-10-06T16:40:13.533+0400"} gives {@code +04:00}.
     *
     * @param body   JSON response of the engine, {@code null} if the response has no body
     * @param source request the response is received for
     * @return offset of the date or {@code null} if the response has no such date field
     */
    protected ZoneOffset extractOffset(String body, ZoneOffsetSource source) {
        if (body == null) {
            return null;
        }
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(source.getDateField()) + "\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(body);
        if (!matcher.find()) {
            return null;
        }
        return OffsetDateTime.parse(matcher.group(1), source.getDateFormatter()).getOffset();
    }

    /**
     * The cached result of resolving the offset of an engine.
     */
    protected sealed interface ZoneOffsetRecord permits OffsetRecord, UnknownOffsetRecord, UnsupportedRecord {

        long recordedTime();

        long lifetimeInMillis();

        default boolean isActualAt(long timeInMillis) {
            return timeInMillis - recordedTime() < lifetimeInMillis();
        }
    }

    /**
     * The offset of the engine server is known.
     */
    protected record OffsetRecord(ZoneOffset offset, long recordedTime,
                                  long lifetimeInMillis) implements ZoneOffsetRecord {
    }

    /**
     * The offset cannot be determined now: the engine is not available or has no data to take the offset from.
     */
    protected record UnknownOffsetRecord(long recordedTime, long lifetimeInMillis) implements ZoneOffsetRecord {
    }

    /**
     * The type of the engine has no sources of the offset. The record never expires.
     */
    protected record UnsupportedRecord() implements ZoneOffsetRecord {

        @Override
        public long recordedTime() {
            return 0;
        }

        @Override
        public long lifetimeInMillis() {
            return Long.MAX_VALUE;
        }

        @Override
        public boolean isActualAt(long timeInMillis) {
            return true;
        }
    }
}
