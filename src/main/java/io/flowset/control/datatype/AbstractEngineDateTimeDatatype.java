/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.datatype;

import io.flowset.control.security.UserTimeZoneResolver;
import io.flowset.control.service.engine.EngineDateTimeConverter;
import io.jmix.core.Messages;
import io.jmix.core.metamodel.datatype.Datatype;
import io.jmix.core.metamodel.datatype.TimeZoneAwareDatatype;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.ParseException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

/**
 * The base of the datatypes of {@link EngineDateTime}. A datatype defines by which clock a date of an engine is
 * presented to the user, in data grids and in fields: see {@link #toUserDateTime(EngineDateTime, UUID)}.
 * <p>
 * For the user a date is formatted in the time zone of the user, with milliseconds and the zone offset (the
 * {@code engineDateTimeFormat} message). Without a locale it is formatted as is, by the clock of the engine, in
 * the ISO-8601 format.
 */
public abstract class AbstractEngineDateTimeDatatype implements Datatype<EngineDateTime>, TimeZoneAwareDatatype {

    protected static final String ENGINE_DATE_TIME_FORMAT_KEY = "engineDateTimeFormat";
    protected static final String DEFAULT_ENGINE_DATE_TIME_FORMAT = "dd/MM/yyyy HH:mm:ss.SSS xxx";

    @Autowired
    protected ObjectProvider<UserTimeZoneResolver> userTimeZoneResolverProvider;
    @Autowired
    protected ObjectProvider<Messages> messagesProvider;
    @Autowired
    protected ObjectProvider<EngineDateTimeConverter> engineDateTimeConverterProvider;

    /**
     * Converts a date of an engine to the date presented to the user.
     *
     * @param value    the date by the clock of the engine, {@code null} if there is no date
     * @param engineId the identifier of the engine, {@code null} for the selected engine
     * @return the date to present, {@code null} if there is no date
     */
    public abstract @Nullable OffsetDateTime toUserDateTime(@Nullable EngineDateTime value, @Nullable UUID engineId);

    /**
     * Converts a date entered by the user to a date of the selected engine: the reverse of
     * {@link #toUserDateTime(EngineDateTime, UUID)}.
     *
     * @param userDateTime the entered date, {@code null} if nothing is entered
     * @return the date by the clock of the engine, {@code null} if nothing is entered
     */
    public abstract @Nullable EngineDateTime toEngineDateTime(@Nullable OffsetDateTime userDateTime);

    @Override
    public String format(@Nullable Object value) {
        return value == null ? "" : DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(((EngineDateTime) value).toOffsetDateTime());
    }

    @Override
    public String format(@Nullable Object value, Locale locale) {
        return format(value, locale, null);
    }

    /**
     * Formats a date of the selected engine for the user. The time zone is always the one resolved by
     * {@link UserTimeZoneResolver}, so that all the dates of engines are shown in the same time zone.
     */
    @Override
    public String format(@Nullable Object value, Locale locale, @Nullable TimeZone timeZone) {
        TimeZone userTimeZone = userTimeZoneResolverProvider.getObject().getTimeZone();
        return formatForUser((EngineDateTime) value, locale, userTimeZone);
    }

    /**
     * Formats a date of the selected engine for the user.
     *
     * @param value    the date by the clock of the selected engine
     * @param locale   the locale of the user
     * @param timeZone the time zone to show the date in
     * @return the formatted date, an empty string if there is no date
     */
    public String formatForUser(@Nullable EngineDateTime value, Locale locale, TimeZone timeZone) {
        return formatUserDateTime(toUserDateTime(value, null), locale, timeZone);
    }

    /**
     * Formats a date of the given engine for the user.
     *
     * @param value    the date by the clock of the engine
     * @param engineId the identifier of the engine, {@code null} if the engine is unknown
     * @param locale   the locale of the user
     * @param timeZone the time zone to show the date in
     * @return the formatted date, an empty string if there is no date
     */
    public String formatForUser(@Nullable EngineDateTime value, @Nullable UUID engineId, Locale locale,
                                TimeZone timeZone) {
        return formatUserDateTime(toUserDateTime(value, engineId), locale, timeZone);
    }

    /**
     * Formats a date that is already converted for the user.
     *
     * @param userDateTime the date to present
     * @param locale       the locale of the user
     * @param timeZone     the time zone to show the date in
     * @return the formatted date, an empty string if there is no date
     */
    public String formatUserDateTime(@Nullable OffsetDateTime userDateTime, Locale locale, TimeZone timeZone) {
        if (userDateTime == null) {
            return "";
        }
        return getEngineDateTimeFormatter(locale).format(userDateTime.atZoneSameInstant(timeZone.toZoneId()));
    }

    @Override
    public @Nullable EngineDateTime parse(@Nullable String value) throws ParseException {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return EngineDateTime.of(OffsetDateTime.parse(value.trim()));
        } catch (DateTimeParseException e) {
            throw new ParseException(e.getMessage(), e.getErrorIndex());
        }
    }

    /**
     * Parses a date formatted for the user: the reverse of {@link #format(Object, Locale)}.
     */
    @Override
    public @Nullable EngineDateTime parse(@Nullable String value, Locale locale) throws ParseException {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            OffsetDateTime userDateTime = OffsetDateTime.parse(value.trim(), getEngineDateTimeFormatter(locale));
            return toEngineDateTime(userDateTime);
        } catch (DateTimeParseException e) {
            throw new ParseException(e.getMessage(), e.getErrorIndex());
        }
    }

    /**
     * Returns the formatter used to show engine dates: with milliseconds and the offset of the time zone the date
     * is shown in.
     *
     * @param locale the locale of the current user
     * @return formatter built from the {@code engineDateTimeFormat} message
     */
    protected DateTimeFormatter getEngineDateTimeFormatter(Locale locale) {
        String pattern = messagesProvider.getObject().getMessage(ENGINE_DATE_TIME_FORMAT_KEY, locale);
        if (ENGINE_DATE_TIME_FORMAT_KEY.equals(pattern)) {
            pattern = DEFAULT_ENGINE_DATE_TIME_FORMAT;
        }
        return DateTimeFormatter.ofPattern(pattern, locale);
    }
}
