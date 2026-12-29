/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import io.flowset.control.security.UserTimeZoneResolver;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.core.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.text.ParseException;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Formatting of engine dates")
class EngineDateTimeDatatypeTest {

    private static final String FORMAT = "dd/MM/yyyy h:mm:ss.SSS a xxx";
    private static final EngineDateTime ENGINE_DATE = EngineDateTime.of(OffsetDateTime.parse("2026-10-30T12:08:15.123Z"));
    /**
     * {@link #ENGINE_DATE} by the clock of Flowset Control: the clock of the engine is 5 seconds ahead.
     */
    private static final OffsetDateTime USER_DATE = OffsetDateTime.parse("2026-10-30T12:08:10.123Z");
    private static final UUID OTHER_ENGINE_ID = UUID.fromString("0f1c2a3b-0000-4000-8000-000000000002");

    private EngineDateTimeDatatype datatype;
    private Messages messages;
    private EngineDateTimeConverter converter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        messages = mock(Messages.class);
        when(messages.getMessage("engineDateTimeFormat", Locale.ENGLISH)).thenReturn(FORMAT);
        ObjectProvider<Messages> messagesProvider = mock(ObjectProvider.class);
        when(messagesProvider.getObject()).thenReturn(messages);

        converter = mock(EngineDateTimeConverter.class);
        when(converter.toUserDateTime(ENGINE_DATE)).thenReturn(USER_DATE);
        when(converter.toEngineDateTime(any(OffsetDateTime.class)))
                .thenAnswer(invocation -> EngineDateTime.of(invocation.<OffsetDateTime>getArgument(0).plusSeconds(5)));
        ObjectProvider<EngineDateTimeConverter> converterProvider = mock(ObjectProvider.class);
        when(converterProvider.getObject()).thenReturn(converter);

        UserTimeZoneResolver userTimeZoneResolver = mock(UserTimeZoneResolver.class);
        when(userTimeZoneResolver.getTimeZone()).thenReturn(TimeZone.getTimeZone("Europe/Moscow"));
        ObjectProvider<UserTimeZoneResolver> userTimeZoneResolverProvider = mock(ObjectProvider.class);
        when(userTimeZoneResolverProvider.getObject()).thenReturn(userTimeZoneResolver);

        datatype = new EngineDateTimeDatatype();
        datatype.messagesProvider = messagesProvider;
        datatype.engineDateTimeConverterProvider = converterProvider;
        datatype.userTimeZoneResolverProvider = userTimeZoneResolverProvider;
    }

    @Test
    @DisplayName("Engine date is shown by the clock of Flowset Control with milliseconds and the zone offset")
    void givenTimeZone_whenFormatForUser_thenConvertedDateWithMillisecondsAndOffsetShown() {
        // given, when
        String moscow = datatype.formatForUser(ENGINE_DATE, Locale.ENGLISH, TimeZone.getTimeZone("Europe/Moscow"));
        String utc = datatype.formatForUser(ENGINE_DATE, Locale.ENGLISH, TimeZone.getTimeZone("UTC"));

        // then
        assertThat(moscow).isEqualTo("30/10/2026 3:08:10.123 PM +03:00");
        assertThat(utc).isEqualTo("30/10/2026 12:08:10.123 PM +00:00");
    }

    @Test
    @DisplayName("Engine date in a data grid is shown in the time zone of the user, not in the passed one")
    void givenAnyTimeZone_whenFormat_thenUserTimeZoneUsed() {
        // given, when
        String withTimeZone = datatype.format(ENGINE_DATE, Locale.ENGLISH, TimeZone.getTimeZone("Asia/Tokyo"));
        String withoutTimeZone = datatype.format(ENGINE_DATE, Locale.ENGLISH);

        // then
        assertThat(withTimeZone).isEqualTo("30/10/2026 3:08:10.123 PM +03:00");
        assertThat(withoutTimeZone).isEqualTo(withTimeZone);
    }

    @Test
    @DisplayName("Date of a not selected engine is converted by the clock of that engine")
    void givenEngineId_whenFormatForUser_thenClockOfThatEngineUsed() {
        // given
        when(converter.toUserDateTime(eq(ENGINE_DATE), eq(OTHER_ENGINE_ID)))
                .thenReturn(OffsetDateTime.parse("2026-10-30T12:09:15.123Z"));

        // when
        String text = datatype.formatForUser(ENGINE_DATE, OTHER_ENGINE_ID, Locale.ENGLISH, TimeZone.getTimeZone("UTC"));

        // then
        assertThat(text).isEqualTo("30/10/2026 12:09:15.123 PM +00:00");
    }

    @Test
    @DisplayName("Default format is used when the format message is not defined")
    void givenNoFormatMessage_whenFormatForUser_thenDefaultFormatUsed() {
        // given
        when(messages.getMessage("engineDateTimeFormat", Locale.ENGLISH)).thenReturn("engineDateTimeFormat");

        // when
        String text = datatype.formatForUser(ENGINE_DATE, Locale.ENGLISH, TimeZone.getTimeZone("Europe/Moscow"));

        // then
        assertThat(text).isEqualTo("30/10/2026 15:08:10.123 +03:00");
    }

    @Test
    @DisplayName("Empty string is returned when there is no date")
    void givenNoDate_whenFormat_thenEmptyStringReturned() {
        // given, when, then
        assertThat(datatype.formatForUser(null, Locale.ENGLISH, TimeZone.getTimeZone("UTC"))).isEmpty();
        assertThat(datatype.format(null, Locale.ENGLISH)).isEmpty();
        assertThat(datatype.format(null)).isEmpty();
    }

    @Test
    @DisplayName("Date formatted for the user is parsed back to the same engine date")
    void givenDateFormattedForUser_whenParse_thenSameEngineDateReturned() throws ParseException {
        // given
        String text = datatype.format(ENGINE_DATE, Locale.ENGLISH);

        // when
        EngineDateTime parsed = datatype.parse(text, Locale.ENGLISH);

        // then
        assertThat(parsed).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Without a locale an engine date is written by the clock of the engine and read back")
    void givenNoLocale_whenFormatAndParse_thenEngineClockKept() throws ParseException {
        // given, when
        String text = datatype.format(ENGINE_DATE);
        EngineDateTime parsed = datatype.parse(text);

        // then
        assertThat(text).isEqualTo("2026-10-30T12:08:15.123Z");
        assertThat(parsed).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Blank text is parsed to no date and wrong text is rejected")
    void givenBlankOrWrongText_whenParse_thenNullOrParseException() throws ParseException {
        // given, when, then
        assertThat(datatype.parse(" ")).isNull();
        assertThat(datatype.parse(null, Locale.ENGLISH)).isNull();
        assertThatThrownBy(() -> datatype.parse("yesterday")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> datatype.parse("yesterday", Locale.ENGLISH)).isInstanceOf(ParseException.class);
    }
}
