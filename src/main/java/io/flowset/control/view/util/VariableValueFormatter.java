/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.view.util;

import io.flowset.control.entity.variable.CamundaVariableType;
import io.flowset.control.security.UserTimeZoneResolver;
import io.flowset.control.service.variable.VariableUtils;
import io.jmix.core.Messages;
import io.jmix.core.metamodel.datatype.FormatStrings;
import io.jmix.core.metamodel.datatype.FormatStringsRegistry;
import io.jmix.core.security.CurrentAuthentication;
import lombok.AllArgsConstructor;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.Locale;

/**
 * Formats values of process variables for showing as a text, e.g. in data grid columns.
 * <p>
 * Date values are shown the way the user enters them in the variable dialog, with seconds added and in the time
 * zone of the current user, whether the value is still a Java object entered in the UI or a string received from
 * a BPM engine. Other values are shown
 * as their string representation.
 */
@Component("control_VariableValueFormatter")
@AllArgsConstructor
public class VariableValueFormatter {

    protected static final String DATE_TIME_FORMAT_KEY = "variableDateTimeFormat";
    protected static final String DEFAULT_DATE_TIME_FORMAT = "dd/MM/yyyy HH:mm:ss";

    protected final Messages messages;
    protected final CurrentAuthentication currentAuthentication;
    protected final FormatStringsRegistry formatStringsRegistry;
    protected final UserTimeZoneResolver userTimeZoneResolver;

    /**
     * Formats a variable value.
     *
     * @param type  the variable type received from a BPM engine, {@code null} if it is unknown
     * @param value the variable value, {@code null} if the variable has no value
     * @return the text to show, {@code null} if the variable has no value
     */
    @Nullable
    public String format(@Nullable String type, @Nullable Object value) {
        if (value == null) {
            return null;
        }

        Object dateValue = toDateValue(type, value);
        if (dateValue instanceof Date date) {
            // The same time zone as in the date-time fields the value is entered in.
            return formatDateTime(LocalDateTime.ofInstant(date.toInstant(),
                    userTimeZoneResolver.getTimeZone().toZoneId()));
        }
        if (dateValue instanceof LocalDateTime localDateTime) {
            return formatDateTime(localDateTime);
        }
        if (dateValue instanceof LocalDate localDate) {
            return formatDate(localDate);
        }
        return value.toString();
    }

    /**
     * Converts a value of a date variable to a Java date object.
     *
     * @return {@link Date} for a date string; {@code value} as is if it is not a date string or cannot be parsed
     */
    protected Object toDateValue(@Nullable String type, Object value) {
        if (!(value instanceof String stringValue)) {
            return value;
        }
        if (!Strings.CI.equals(type, CamundaVariableType.DATE.getId())) {
            return value;
        }
        try {
            return VariableUtils.parseDateValue(stringValue);
        } catch (DateTimeParseException e) {
            return value;
        }
    }

    protected String formatDateTime(LocalDateTime dateTime) {
        Locale locale = getLocale();
        String pattern = messages.getMessage(DATE_TIME_FORMAT_KEY, locale);
        if (DATE_TIME_FORMAT_KEY.equals(pattern)) {
            pattern = DEFAULT_DATE_TIME_FORMAT;
        }
        return DateTimeFormatter.ofPattern(pattern, locale).format(dateTime);
    }

    protected String formatDate(LocalDate date) {
        Locale locale = getLocale();
        FormatStrings formatStrings = formatStringsRegistry.getFormatStringsOrNull(locale);
        if (formatStrings == null) {
            return date.toString();
        }
        return DateTimeFormatter.ofPattern(formatStrings.getDateFormat(), locale).format(date);
    }

    protected Locale getLocale() {
        return currentAuthentication.isSet() ? currentAuthentication.getLocale() : Locale.getDefault();
    }
}
