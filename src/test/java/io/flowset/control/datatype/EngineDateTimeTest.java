/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integrationTest")
@DisplayName("Date by the clock of an engine")
class EngineDateTimeTest {

    private static final OffsetDateTime DATE = OffsetDateTime.parse("2026-10-30T15:08:15.123+03:00");

    @Test
    @DisplayName("Engine date keeps the date it is created from")
    void givenOffsetDateTime_whenOf_thenSameDateReturned() {
        // given, when
        EngineDateTime engineDateTime = EngineDateTime.of(DATE);

        // then
        assertThat(engineDateTime.toOffsetDateTime()).isEqualTo(DATE);
        assertThat(engineDateTime.toInstant()).isEqualTo(DATE.toInstant());
        assertThat(engineDateTime.toDate()).isEqualTo(Date.from(DATE.toInstant()));
        assertThat(EngineDateTime.unwrap(engineDateTime)).isEqualTo(DATE);
        assertThat(engineDateTime).hasToString("2026-10-30T15:08:15.123+03:00");
    }

    @Test
    @DisplayName("Engine date is created from a legacy date")
    void givenDate_whenOf_thenSameMomentReturned() {
        // given
        Date date = Date.from(DATE.toInstant());

        // when
        EngineDateTime engineDateTime = EngineDateTime.of(date);

        // then
        assertThat(engineDateTime.toInstant()).isEqualTo(DATE.toInstant());
        assertThat(engineDateTime.toDate()).isEqualTo(date);
    }

    @Test
    @DisplayName("No engine date is created when there is no date")
    void givenNull_whenOf_thenNullReturned() {
        // given, when, then
        assertThat(EngineDateTime.of((OffsetDateTime) null)).isNull();
        assertThat(EngineDateTime.of((Date) null)).isNull();
        assertThat(EngineDateTime.unwrap(null)).isNull();
    }

    @Test
    @DisplayName("Engine dates of the same moment are equal whatever their zone offsets are")
    void givenSameMomentInDifferentOffsets_whenCompare_thenEqual() {
        // given
        EngineDateTime moscow = EngineDateTime.of(DATE);
        EngineDateTime utc = EngineDateTime.of(OffsetDateTime.parse("2026-10-30T12:08:15.123Z"));

        // when, then
        assertThat(moscow).isEqualTo(utc).hasSameHashCodeAs(utc);
        assertThat(moscow).isEqualByComparingTo(utc);
        assertThat(moscow.isAfter(utc)).isFalse();
        assertThat(moscow.isBefore(utc)).isFalse();
    }

    @Test
    @DisplayName("Engine dates are ordered by the moment")
    void givenDifferentMoments_whenCompare_thenOrderedByMoment() {
        // given
        EngineDateTime earlier = EngineDateTime.of(DATE);
        EngineDateTime later = EngineDateTime.of(DATE.plusNanos(1_000_000));

        // when, then
        assertThat(earlier).isNotEqualTo(later).isLessThan(later);
        assertThat(later.isAfter(earlier)).isTrue();
        assertThat(earlier.isBefore(later)).isTrue();
    }

    @Test
    @DisplayName("Engine date is written to JSON as a date and read back")
    void givenEngineDateTime_whenWrittenToJsonAndRead_thenSameMomentReturned() {
        // given
        ObjectMapper objectMapper = JsonMapper.builder().build();
        EngineDateTime engineDateTime = EngineDateTime.of(DATE);

        // when
        String json = objectMapper.writeValueAsString(Map.of("dueDate", engineDateTime));
        String plainJson = objectMapper.writeValueAsString(Map.of("dueDate", DATE));
        EngineDateTime read = objectMapper.readValue(objectMapper.writeValueAsString(engineDateTime),
                EngineDateTime.class);

        // then
        assertThat(json).isEqualTo(plainJson);
        assertThat(read).isEqualTo(engineDateTime);
    }
}
