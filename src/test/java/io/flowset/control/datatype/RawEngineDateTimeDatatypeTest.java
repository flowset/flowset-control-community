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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Datatype of engine dates shown as they are stored in the engine")
class RawEngineDateTimeDatatypeTest {

    private static final OffsetDateTime DATE = OffsetDateTime.parse("2026-10-30T12:08:15.123Z");
    private static final EngineDateTime ENGINE_DATE = EngineDateTime.of(DATE);

    private EngineDateTimeConverter converter;
    private RawEngineDateTimeDatatype datatype;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        Messages messages = mock(Messages.class);
        when(messages.getMessage("engineDateTimeFormat", Locale.ENGLISH)).thenReturn("dd/MM/yyyy h:mm:ss.SSS a xxx");
        ObjectProvider<Messages> messagesProvider = mock(ObjectProvider.class);
        when(messagesProvider.getObject()).thenReturn(messages);

        converter = mock(EngineDateTimeConverter.class);
        ObjectProvider<EngineDateTimeConverter> converterProvider = mock(ObjectProvider.class);
        when(converterProvider.getObject()).thenReturn(converter);

        UserTimeZoneResolver userTimeZoneResolver = mock(UserTimeZoneResolver.class);
        when(userTimeZoneResolver.getTimeZone()).thenReturn(TimeZone.getTimeZone("Europe/Moscow"));
        ObjectProvider<UserTimeZoneResolver> userTimeZoneResolverProvider = mock(ObjectProvider.class);
        when(userTimeZoneResolverProvider.getObject()).thenReturn(userTimeZoneResolver);

        datatype = new RawEngineDateTimeDatatype();
        datatype.messagesProvider = messagesProvider;
        datatype.engineDateTimeConverterProvider = converterProvider;
        datatype.userTimeZoneResolverProvider = userTimeZoneResolverProvider;
    }

    @Test
    @DisplayName("Date is shown by the clock of the engine in the time zone of the user")
    void givenEngineDate_whenFormat_thenClockDifferenceNotApplied() {
        // given, when
        String text = datatype.format(ENGINE_DATE, Locale.ENGLISH);

        // then
        assertThat(text).isEqualTo("30/10/2026 3:08:15.123 PM +03:00");
        verifyNoInteractions(converter);
    }

    @Test
    @DisplayName("Date of an engine that is not selected is not corrected either")
    void givenEngineId_whenToUserDateTime_thenSameDateReturned() {
        // given, when
        OffsetDateTime userDateTime = datatype.toUserDateTime(ENGINE_DATE, UUID.randomUUID());

        // then
        assertThat(userDateTime).isEqualTo(DATE);
        verifyNoInteractions(converter);
    }

    @Test
    @DisplayName("Shown date is parsed back to the same engine date")
    void givenFormattedDate_whenParse_thenSameEngineDateReturned() throws ParseException {
        // given
        String text = datatype.format(ENGINE_DATE, Locale.ENGLISH);

        // when
        EngineDateTime parsed = datatype.parse(text, Locale.ENGLISH);

        // then
        assertThat(parsed).isEqualTo(ENGINE_DATE);
        verifyNoInteractions(converter);
    }

    @Test
    @DisplayName("No date stays no date")
    void givenNoDate_whenConvert_thenNullReturned() {
        // given, when, then
        assertThat(datatype.toUserDateTime(null, null)).isNull();
        assertThat(datatype.toEngineDateTime(null)).isNull();
    }
}
