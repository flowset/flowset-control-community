/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.service.engine;

import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.entity.engine.BpmEngine;
import io.flowset.control.property.EngineProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Conversion of dates between the clocks of an engine and Flowset Control")
class EngineDateTimeConverterTest {

    private static final UUID SELECTED_ENGINE_ID = UUID.fromString("0f1c2a3b-0000-4000-8000-000000000001");
    private static final UUID OTHER_ENGINE_ID = UUID.fromString("0f1c2a3b-0000-4000-8000-000000000002");
    private static final OffsetDateTime ENGINE_DATE = OffsetDateTime.parse("2026-10-30T12:08:15.123Z");
    private static final OffsetDateTime USER_DATE = OffsetDateTime.parse("2026-10-30T12:08:10.123Z");

    private EngineService engineService;
    private EngineTimeService engineTimeService;
    private EngineDateTimeConverter converter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        engineService = mock(EngineService.class);
        engineTimeService = mock(EngineTimeService.class);
        ObjectProvider<EngineService> engineServiceProvider = mock(ObjectProvider.class);
        when(engineServiceProvider.getIfAvailable()).thenReturn(engineService);
        ObjectProvider<EngineTimeService> engineTimeServiceProvider = mock(ObjectProvider.class);
        when(engineTimeServiceProvider.getIfAvailable()).thenReturn(engineTimeService);

        EngineProperties engineProperties = new EngineProperties(null, "Camunda", null, 10_000L, 3_600_000L, 60_000L, 2_000L);
        converter = new EngineDateTimeConverter(engineServiceProvider, engineTimeServiceProvider, engineProperties);
    }

    @Test
    @DisplayName("Clock difference is subtracted from an engine date to get the date shown to the user")
    void givenEngineClockAhead_whenToUserDateTime_thenDifferenceSubtracted() {
        // given
        givenSelectedEngineWithClockDifference(5_000L);

        // when
        OffsetDateTime userDate = converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE));

        // then
        assertThat(userDate).isEqualTo(USER_DATE);
    }

    @Test
    @DisplayName("Clock difference smaller than the threshold is a measurement error: dates are not changed")
    void givenClockDifferenceBelowThreshold_whenConvert_thenDatesNotChanged() {
        // given
        givenSelectedEngineWithClockDifference(1_999L);

        // when
        OffsetDateTime userDate = converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE));
        EngineDateTime engineDate = converter.toEngineDateTime(USER_DATE);

        // then
        assertThat(userDate).isEqualTo(ENGINE_DATE);
        assertThat(engineDate.toOffsetDateTime()).isEqualTo(USER_DATE);
    }

    @Test
    @DisplayName("Negative clock difference smaller than the threshold is ignored too")
    void givenEngineClockSlightlyBehind_whenToUserDateTime_thenDateNotChanged() {
        // given
        givenSelectedEngineWithClockDifference(-1_500L);

        // when
        OffsetDateTime userDate = converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE));

        // then
        assertThat(userDate).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Clock difference equal to the threshold is applied, also when the engine clock is behind")
    void givenClockDifferenceAtThreshold_whenToUserDateTime_thenDifferenceApplied() {
        // given
        givenSelectedEngineWithClockDifference(-2_000L);

        // when
        OffsetDateTime userDate = converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE));

        // then
        assertThat(userDate).isEqualTo(ENGINE_DATE.plusSeconds(2));
    }

    @Test
    @DisplayName("Clock difference is added to a date entered by the user to get the date for the engine")
    void givenEngineClockAhead_whenToEngineDateTime_thenDifferenceAdded() {
        // given
        givenSelectedEngineWithClockDifference(5_000L);

        // when
        EngineDateTime engineDate = converter.toEngineDateTime(USER_DATE);

        // then
        assertThat(engineDate.toOffsetDateTime()).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Date entered by the user is shown unchanged after it is sent to the engine and received back")
    void givenEngineClockBehind_whenConvertedToEngineAndBack_thenSameDateReturned() {
        // given
        givenSelectedEngineWithClockDifference(-90_000L);

        // when
        EngineDateTime engineDate = converter.toEngineDateTime(USER_DATE);
        OffsetDateTime shownDate = converter.toUserDateTime(engineDate);

        // then
        assertThat(engineDate.toOffsetDateTime()).isEqualTo(USER_DATE.minusSeconds(90));
        assertThat(shownDate).isEqualTo(USER_DATE);
    }

    @Test
    @DisplayName("Clock difference of the given engine is used instead of the selected engine")
    void givenEngineId_whenConvert_thenClockDifferenceOfThatEngineUsed() {
        // given
        givenSelectedEngineWithClockDifference(5_000L);
        when(engineTimeService.getEngineOffsetInMillis(OTHER_ENGINE_ID)).thenReturn(60_000L);

        // when
        OffsetDateTime userDate = converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE), OTHER_ENGINE_ID);
        EngineDateTime engineDate = converter.toEngineDateTime(USER_DATE, OTHER_ENGINE_ID);

        // then
        assertThat(userDate).isEqualTo(ENGINE_DATE.minusMinutes(1));
        assertThat(engineDate.toOffsetDateTime()).isEqualTo(USER_DATE.plusMinutes(1));
    }

    @Test
    @DisplayName("Date is converted as is when no engine is selected")
    void givenNoSelectedEngine_whenConvert_thenDateReturnedAsIs() {
        // given
        when(engineService.getSelectedEngine()).thenReturn(null);

        // when, then
        assertThat(converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE))).isEqualTo(ENGINE_DATE);
        assertThat(converter.toEngineDateTime(USER_DATE).toOffsetDateTime()).isEqualTo(USER_DATE);
    }

    @Test
    @DisplayName("Date is converted as is when the clock difference of the engine is unknown")
    void givenUnknownClockDifference_whenConvert_thenDateReturnedAsIs() {
        // given
        givenSelectedEngineWithClockDifference(null);

        // when, then
        assertThat(converter.toUserDateTime(EngineDateTime.of(ENGINE_DATE))).isEqualTo(ENGINE_DATE);
        assertThat(converter.toEngineDateTime(USER_DATE).toOffsetDateTime()).isEqualTo(USER_DATE);
    }

    @Test
    @DisplayName("Empty date stays empty")
    void givenNoDate_whenConvert_thenNullReturned() {
        // given, when, then
        assertThat(converter.toUserDateTime(null)).isNull();
        assertThat(converter.toEngineDateTime(null)).isNull();
    }

    private void givenSelectedEngineWithClockDifference(Long differenceMillis) {
        BpmEngine engine = mock(BpmEngine.class);
        when(engine.getId()).thenReturn(SELECTED_ENGINE_ID);
        when(engineService.getSelectedEngine()).thenReturn(engine);
        when(engineTimeService.getEngineOffsetInMillis(SELECTED_ENGINE_ID)).thenReturn(differenceMillis);
    }
}
