/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.uicomponent.datetimepicker;

import io.flowset.control.datatype.AbstractEngineDateTimeDatatype;
import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.datatype.EngineDateTimeDatatype;
import io.flowset.control.datatype.RawEngineDateTimeDatatype;
import io.flowset.control.security.UserTimeZoneResolver;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.core.DateTimeTransformations;
import io.jmix.core.metamodel.model.MetaPropertyPath;
import io.jmix.core.metamodel.model.Range;
import io.jmix.flowui.component.delegate.DateTimePickerDelegate;
import io.jmix.flowui.data.EntityValueSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("integrationTest")
@DisplayName("Date-time field for engine dates")
class EngineDateTimePickerTest {

    /**
     * The clock of the engine is 5 seconds ahead of the clock of Flowset Control.
     */
    private static final Duration ENGINE_AHEAD = Duration.ofSeconds(5);
    private static final ZoneId FIELD_ZONE = ZoneId.of("Asia/Tokyo");
    private static final ZoneId USER_ZONE = ZoneId.of("Europe/Moscow");
    private static final OffsetDateTime DATE = OffsetDateTime.parse("2026-10-30T12:08:15.123Z");
    private static final EngineDateTime ENGINE_DATE = EngineDateTime.of(DATE);
    /**
     * {@link #ENGINE_DATE} by the clock of Flowset Control, in the time zone of the field.
     */
    private static final LocalDateTime SHOWN_DATE = LocalDateTime.parse("2026-10-30T21:08:10.123");

    private EngineDateTimeConverter converter;
    private EngineDateTimeDatatype correctedDatatype;
    private DateTimePickerDelegate<Comparable<?>> fieldDelegate;
    private TestPicker picker;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        converter = mock(EngineDateTimeConverter.class);
        when(converter.toUserDateTime(any(EngineDateTime.class))).thenAnswer(invocation ->
                invocation.<EngineDateTime>getArgument(0).toOffsetDateTime().minus(ENGINE_AHEAD));
        when(converter.toEngineDateTime(any(OffsetDateTime.class))).thenAnswer(invocation ->
                EngineDateTime.of(invocation.<OffsetDateTime>getArgument(0).plus(ENGINE_AHEAD)));

        UserTimeZoneResolver userTimeZoneResolver = mock(UserTimeZoneResolver.class);
        when(userTimeZoneResolver.getTimeZone()).thenReturn(TimeZone.getTimeZone(USER_ZONE));

        ObjectProvider<EngineDateTimeConverter> converterProvider = mock(ObjectProvider.class);
        when(converterProvider.getObject()).thenReturn(converter);
        correctedDatatype = new EngineDateTimeDatatype();
        ReflectionTestUtils.setField(correctedDatatype, "engineDateTimeConverterProvider", converterProvider);

        ApplicationContext applicationContext = mock(ApplicationContext.class);
        when(applicationContext.getBean(UserTimeZoneResolver.class)).thenReturn(userTimeZoneResolver);

        fieldDelegate = mock(DateTimePickerDelegate.class);
        givenFieldDatatype(correctedDatatype);

        picker = new TestPicker(applicationContext, fieldDelegate);
        picker.setZoneId(FIELD_ZONE);
    }

    @Test
    @DisplayName("Engine date is shown by the clock of Flowset Control in the time zone of the field")
    void givenEngineDate_whenConvertToPresentation_thenClockDifferenceSubtracted() {
        // given, when
        LocalDateTime shown = picker.toPresentation(ENGINE_DATE);

        // then
        assertThat(shown).isEqualTo(SHOWN_DATE);
    }

    @Test
    @DisplayName("Entered date is converted to an engine date by the clock of the engine")
    void givenEngineDateField_whenConvertToModel_thenEngineDateWithClockDifferenceReturned() {
        // given, when
        Comparable<?> model = picker.toModel(SHOWN_DATE);

        // then
        assertThat(model).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Engine date is not changed when it is shown and read back")
    void givenEngineDate_whenShownAndReadBack_thenSameEngineDateReturned() {
        // given, when
        Comparable<?> model = picker.toModel(picker.toPresentation(ENGINE_DATE));

        // then
        assertThat(model).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Engine date is shown in the time zone of the user when the field has no time zone")
    void givenNoFieldTimeZone_whenConvert_thenUserTimeZoneUsed() {
        // given
        picker.setZoneId(null);
        LocalDateTime shownInUserZone = LocalDateTime.parse("2026-10-30T15:08:10.123");

        // when
        LocalDateTime shown = picker.toPresentation(ENGINE_DATE);
        Comparable<?> model = picker.toModel(shownInUserZone);

        // then
        assertThat(shown).isEqualTo(shownInUserZone);
        assertThat(model).isEqualTo(ENGINE_DATE);
    }

    @Test
    @DisplayName("Raw engine date is shown and read by the clock of the engine, without the clock difference")
    void givenRawEngineDateField_whenConvert_thenClockDifferenceNotApplied() {
        // given
        givenFieldDatatype(new RawEngineDateTimeDatatype());
        LocalDateTime sameMomentInFieldZone = LocalDateTime.parse("2026-10-30T21:08:15.123");

        // when
        LocalDateTime shown = picker.toPresentation(ENGINE_DATE);
        Comparable<?> model = picker.toModel(sameMomentInFieldZone);

        // then
        assertThat(shown).isEqualTo(sameMomentInFieldZone);
        assertThat(model).isEqualTo(ENGINE_DATE);
        verify(converter, never()).toUserDateTime(any());
        verify(converter, never()).toEngineDateTime(any());
    }

    @Test
    @DisplayName("Datatype of the bound entity attribute defines how the engine date is shown")
    void givenFieldBoundToRawAttribute_whenConvertToPresentation_thenAttributeDatatypeUsed() {
        // given
        Range range = mock(Range.class);
        when(range.isDatatype()).thenReturn(true);
        when(range.asDatatype()).thenAnswer(invocation -> new RawEngineDateTimeDatatype());
        MetaPropertyPath propertyPath = mock(MetaPropertyPath.class);
        when(propertyPath.getRange()).thenReturn(range);
        EntityValueSource<?, ?> valueSource = mock(EntityValueSource.class);
        when(valueSource.getMetaPropertyPath()).thenReturn(propertyPath);
        when(fieldDelegate.getValueSource()).thenAnswer(invocation -> valueSource);

        // when
        LocalDateTime shown = picker.toPresentation(ENGINE_DATE);

        // then
        assertThat(shown).isEqualTo(LocalDateTime.parse("2026-10-30T21:08:15.123"));
    }

    @Test
    @DisplayName("Date that is not an engine date is only moved to the time zone of the field")
    void givenOffsetDateTimeField_whenConvert_thenClockDifferenceNotApplied() {
        // given
        givenValueType(OffsetDateTime.class);
        LocalDateTime sameMomentInFieldZone = LocalDateTime.parse("2026-10-30T21:08:15.123");

        // when
        LocalDateTime shown = picker.toPresentation(DATE);
        Comparable<?> model = picker.toModel(sameMomentInFieldZone);

        // then
        assertThat(shown).isEqualTo(sameMomentInFieldZone);
        assertThat(model).isInstanceOf(OffsetDateTime.class);
        assertThat(((OffsetDateTime) model).toInstant()).isEqualTo(DATE.toInstant());
        verify(converter, never()).toUserDateTime(any());
        verify(converter, never()).toEngineDateTime(any());
    }

    @Test
    @DisplayName("Legacy date value is not treated as an engine date")
    void givenDateField_whenConvert_thenClockDifferenceNotApplied() {
        // given
        givenValueType(Date.class);
        Date date = Date.from(DATE.toInstant());

        // when
        LocalDateTime shown = picker.toPresentation(date);
        Comparable<?> model = picker.toModel(shown);

        // then
        assertThat(shown).isEqualTo(LocalDateTime.parse("2026-10-30T21:08:15.123"));
        assertThat(model).isEqualTo(date);
    }

    @Test
    @DisplayName("Empty value stays empty")
    void givenNoValue_whenConvert_thenNullReturned() {
        // given, when, then
        assertThat(picker.toPresentation(null)).isNull();
        assertThat(picker.toModel(null)).isNull();
    }

    private void givenValueType(Class<?> valueType) {
        when(fieldDelegate.getDatatype()).thenReturn(null);
        when(fieldDelegate.getValueType()).thenAnswer(invocation -> valueType);
    }

    private void givenFieldDatatype(AbstractEngineDateTimeDatatype datatype) {
        when(fieldDelegate.getDatatype()).thenAnswer(invocation -> datatype);
        when(fieldDelegate.getValueType()).thenAnswer(invocation -> EngineDateTime.class);
    }

    /**
     * The field without the Spring infrastructure: its collaborators are set directly.
     */
    private static class TestPicker extends EngineDateTimePicker<Comparable<?>> {

        TestPicker(ApplicationContext applicationContext, DateTimePickerDelegate<Comparable<?>> fieldDelegate) {
            this.applicationContext = applicationContext;
            this.dateTimeTransformations = new DateTimeTransformations();
            this.fieldDelegate = fieldDelegate;
        }

        LocalDateTime toPresentation(Comparable<?> modelValue) {
            return convertToPresentation(modelValue);
        }

        Comparable<?> toModel(LocalDateTime presentationValue) {
            return convertToModel(presentationValue);
        }
    }
}
