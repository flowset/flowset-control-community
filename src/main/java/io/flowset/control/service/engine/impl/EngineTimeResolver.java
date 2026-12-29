package io.flowset.control.service.engine.impl;

import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineProperties;
import io.flowset.control.service.engine.EngineService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Internal bean manages engines time offsets.<br/>
 * Engine time effectful service calls should be provided via parameter lambda actions.
 * <p>
 * For each registered engine the result of the last call is stored: either the computed offset or a mark that the
 * call failed, i.e. the engine time is unavailable. Both have the same lifetime: until it expires the engine is not
 * called again.
 * <p>
 * An engine whose type has no source of time is registered as not supported by
 * {@link #registerUnsupported(UUID)}. Such a record does not expire, so the engine is neither loaded nor called
 * again until the record is removed by {@link #invalidate(UUID)}, e.g. when the engine settings, including its
 * type, are changed. The resolver only keeps the record: whether the engine is supported is decided by the one
 * that requests the engine.
 */
@RequiredArgsConstructor
@Component("control_EngineTimeResolver")
public class EngineTimeResolver {

    private final ConcurrentMap<UUID, EngineTimeRecord> records = new ConcurrentHashMap<>();
    /**
     * Engines whose time is being actualized right now. A concurrent actualization of the same engine is skipped:
     * its caller uses the record registered so far instead of making one more request to the engine.
     */
    private final Set<UUID> inProgressSet = ConcurrentHashMap.newKeySet();

    private final EngineService engineService;

    private final EngineProperties engineProperties;

    /**
     * Actualize offset for engine with id using effectful action (action should call #registerEngineTime(UUID, Supplier) at least once)
     *
     * @param engineId            engine
     * @param actualizationAction effectful call action
     */
    public void actualizeEngineTime(UUID engineId, Consumer<BpmEngine> actualizationAction) {
        if (!inProgressSet.add(engineId)) {
            return;
        }

        try {
            EngineTimeRecord record = records.get(engineId);
            if (record != null && record.isActualAt(System.currentTimeMillis())) {
                return;
            }

            BpmEngine engine = engineService.findEngineByUuid(engineId);
            if (engine == null) {
                invalidate(engineId);
                return;
            }
            try {
                actualizationAction.accept(engine);
            } catch (Exception e) {
                // The action can fail before it calls the engine, so the failure is registered here too.
                registerError(engineId);
            }
        } finally {
            // Released on every way out, so that the offset can be actualized again when the record expires.
            inProgressSet.remove(engineId);
        }
    }

    /**
     * Calculate and register engine time offset with single HTTP call transparently.
     * If the call fails, the engine stays registered and is marked as the one with unavailable time.
     *
     * @param engineId    engine id
     * @param requestBody HTTP call (as least extra actions as possible for precise RTT calculating)
     * @param <T>         result type
     * @return HTTP call result
     */
    public <T> ResponseEntity<T> registerEngineTime(UUID engineId, Supplier<ResponseEntity<T>> requestBody) {
        try {
            long requestMonotonicTimeInMillis = System.nanoTime() / 1_000_000;
            ResponseEntity<T> responseEntity = requestBody.get();
            long retrieveMonotonicTimeInMillis = System.nanoTime() / 1_000_000;
            long rttInMillis = (retrieveMonotonicTimeInMillis - requestMonotonicTimeInMillis);

            long retrieveSystemTimeInMillis = System.currentTimeMillis();
            long engineServerDateInMillis = responseEntity.getHeaders().getDate();
            records.put(engineId, new OffsetRecord(
                    computeOffsetInMillis(engineServerDateInMillis, rttInMillis, retrieveSystemTimeInMillis),
                    rttInMillis,
                    retrieveSystemTimeInMillis,
                    engineProperties.getOffsetLifetimeInMillis()
            ));
            return responseEntity;
        } catch (Exception e) {
            registerError(engineId);
            throw e;
        }
    }

    /**
     * Remove engine from register.
     *
     * @param engineId engine
     */
    public void invalidate(UUID engineId) {
        records.remove(engineId);
    }

    /**
     * Check if the record of the engine, either its time offset or the mark of an error, is still actual.
     *
     * @param engineId engine
     * @return true if the record is still actual
     */
    public boolean isActual(UUID engineId) {
        EngineTimeRecord record = records.get(engineId);

        if (record == null) {
            return false;
        }

        return record.isActualAt(System.currentTimeMillis());
    }

    /**
     * Check if the last call to the engine failed, i.e. its time is unavailable.
     *
     * @param engineId engine
     * @return true if the engine is registered with the mark of an error
     */
    public boolean isUnavailable(UUID engineId) {
        return records.get(engineId) instanceof ErrorRecord;
    }

    /**
     * Check if the engine is stored as the one whose time cannot be obtained at all, unlike
     * {@link #isUnavailable(UUID)}, which tells that a call to the engine failed. Only the record is read.
     *
     * @param engineId engine
     * @return true if the engine is registered as not supported; false otherwise, including the engine that is not
     * registered yet
     */
    public boolean isStoredUnsupported(UUID engineId) {
        return records.get(engineId) instanceof UnsupportedRecord;
    }

    /**
     * Registers the engine as the one whose time cannot be obtained because of its type. The record does not
     * expire, so the engine is not asked for its time until {@link #invalidate(UUID)} is called.
     *
     * @param engineId engine
     */
    public void registerUnsupported(UUID engineId) {
        records.put(engineId, new UnsupportedRecord());
    }

    /**
     * Returns offset registered for engine.
     *
     * @param engineId engine
     * @return offset for engine or null if it is not registered or its time is unavailable
     */
    @Nullable
    public Long getEngineOffsetInMillis(UUID engineId) {
        if (records.get(engineId) instanceof OffsetRecord offsetRecord) {
            return offsetRecord.offset();
        }

        return null;
    }

    /**
     * Returns engine time computed with registered offset.
     *
     * @param engineId engine
     * @return engine time in millis or null if the engine is not registered or its time is unavailable
     */
    @Nullable
    public Long getEngineTimeInMillis(UUID engineId) {
        if (records.get(engineId) instanceof OffsetRecord offsetRecord) {
            return offsetRecord.offset() + System.currentTimeMillis();
        }

        return null;
    }

    /**
     * Marks the engine as the one with unavailable time. The mark replaces the offset of the engine and lives as
     * long as an offset does.
     *
     * @param engineId engine
     */
    protected void registerError(UUID engineId) {
        records.put(engineId, new ErrorRecord(System.currentTimeMillis(), engineProperties.getOffsetLifetimeInMillis()));
    }

    /**
     * Compute server offset.
     *
     * @param engineServerDateInMs server system date from header (truncated to seconds)
     * @param rttInMs          computed rtt in ms
     * @param retrieveTimeInMs retrieveTime in ms
     * @return server offset
     */
    protected long computeOffsetInMillis(long engineServerDateInMs, long rttInMs, long retrieveTimeInMs) {
        long truncatedRetrieveTimeInMs = Instant.ofEpochMilli(retrieveTimeInMs).truncatedTo(ChronoUnit.SECONDS).toEpochMilli();
        long truncatedRtt = Duration.ofMillis(rttInMs).truncatedTo(ChronoUnit.SECONDS).toMillis();

        return engineServerDateInMs + (truncatedRtt / 2) - truncatedRetrieveTimeInMs;
    }

    /**
     * The result of the last call to a registered engine.
     */
    private sealed interface EngineTimeRecord permits OffsetRecord, ErrorRecord, UnsupportedRecord {

        long recordedTime();

        long lifetimeInMillis();

        default boolean isActualAt(long timeInMillis) {
            return timeInMillis - recordedTime() < lifetimeInMillis();
        }
    }

    /**
     * The engine responded: the offset of its time is known.
     */
    private record OffsetRecord(long offset, long lastRtt, long recordedTime,
                                long lifetimeInMillis) implements EngineTimeRecord {

        @Override
        public boolean isActualAt(long timeInMillis) {
            long lifetime = timeInMillis - recordedTime;

            return lifetime < lastRtt || lifetime < lifetimeInMillis;
        }
    }

    /**
     * The call to the engine failed: its time is unavailable.
     */
    private record ErrorRecord(long recordedTime, long lifetimeInMillis) implements EngineTimeRecord {
    }

    /**
     * The type of the engine has no source of time. The record never expires.
     */
    private record UnsupportedRecord() implements EngineTimeRecord {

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