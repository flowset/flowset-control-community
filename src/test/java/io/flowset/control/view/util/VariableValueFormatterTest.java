/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.view.util;

import io.flowset.control.security.UserTimeZoneResolver;
import io.jmix.core.Messages;
import io.jmix.core.metamodel.datatype.FormatStrings;
import io.jmix.core.metamodel.datatype.FormatStringsRegistry;
import io.jmix.core.security.CurrentAuthentication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Formatting of process variable values")
class VariableValueFormatterTest {

    private static final String DATE_TIME_PATTERN = "dd/MM/yyyy h:mm:ss a";
    private static final ZoneId USER_ZONE = ZoneId.of("Asia/Tokyo");

    private VariableValueFormatter formatter;

    @BeforeEach
    void setUp() {
        Messages messages = mock(Messages.class);
        when(messages.getMessage("variableDateTimeFormat", Locale.ENGLISH)).thenReturn(DATE_TIME_PATTERN);

        CurrentAuthentication currentAuthentication = mock(CurrentAuthentication.class);
        when(currentAuthentication.isSet()).thenReturn(true);
        when(currentAuthentication.getLocale()).thenReturn(Locale.ENGLISH);

        FormatStrings formatStrings = mock(FormatStrings.class);
        when(formatStrings.getDateFormat()).thenReturn("dd/MM/yyyy");
        FormatStringsRegistry formatStringsRegistry = mock(FormatStringsRegistry.class);
        when(formatStringsRegistry.getFormatStringsOrNull(Locale.ENGLISH)).thenReturn(formatStrings);

        UserTimeZoneResolver userTimeZoneResolver = mock(UserTimeZoneResolver.class);
        when(userTimeZoneResolver.getTimeZone()).thenReturn(TimeZone.getTimeZone(USER_ZONE));

        formatter = new VariableValueFormatter(messages, currentAuthentication, formatStringsRegistry,
                userTimeZoneResolver);
    }

    @Test
    @DisplayName("Date entered in the UI is shown in the user time zone, with seconds and without milliseconds")
    void givenDateObject_whenFormat_thenDateTimeWithSecondsReturned() {
        // given
        Date value = Date.from(LocalDateTime.of(2026, 10, 30, 15, 8, 15, 123_000_000)
                .atZone(USER_ZONE).toInstant());

        // when
        String text = formatter.format("Date", value);

        // then
        assertThat(text).isEqualTo("30/10/2026 3:08:15 PM");
    }

    @Test
    @DisplayName("Camunda date string is shown in the user time zone")
    void givenCamundaDateString_whenFormat_thenSameFormatReturned() {
        // given
        String value = "2026-10-30T15:08:15.123+0300";

        // when
        String text = formatter.format("Date", value);

        // then
        assertThat(text).isEqualTo("30/10/2026 9:08:15 PM");
    }

    @Test
    @DisplayName("Local date-time and local date objects are shown in the user format")
    void givenLocalDateObjects_whenFormat_thenUserFormatReturned() {
        // given, when
        String dateTimeText = formatter.format("Object", LocalDateTime.of(2026, 10, 30, 15, 8, 15));
        String dateText = formatter.format("Object", LocalDate.of(2026, 10, 30));

        // then
        assertThat(dateTimeText).isEqualTo("30/10/2026 3:08:15 PM");
        assertThat(dateText).isEqualTo("30/10/2026");
    }

    @Test
    @DisplayName("Values that are not dates are shown as is")
    void givenNotDateValues_whenFormat_thenStringRepresentationReturned() {
        // given, when, then
        assertThat(formatter.format("String", "2026-10-30T15:08:15.123+0300")).isEqualTo("2026-10-30T15:08:15.123+0300");
        assertThat(formatter.format("Date", "not a date")).isEqualTo("not a date");
        assertThat(formatter.format("Long", 42L)).isEqualTo("42");
        assertThat(formatter.format(null, "text")).isEqualTo("text");
        assertThat(formatter.format("Date", null)).isNull();
    }
}
