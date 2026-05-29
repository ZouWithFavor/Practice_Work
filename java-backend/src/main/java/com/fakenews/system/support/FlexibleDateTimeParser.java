package com.fakenews.system.support;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

@Component
public class FlexibleDateTimeParser {

    private static final DateTimeFormatter LOCAL_DATE_TIME_WITH_SPACE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<DateTimeFormatter> FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss Z yyyy", Locale.ENGLISH),
            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            DateTimeFormatter.ISO_ZONED_DATE_TIME,
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            LOCAL_DATE_TIME_WITH_SPACE
    );

    public LocalDateTime parse(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }

        String value = rawValue.trim();
        for (DateTimeFormatter formatter : FORMATTERS) {
            try {
                if (formatter == DateTimeFormatter.ISO_LOCAL_DATE_TIME || formatter == LOCAL_DATE_TIME_WITH_SPACE) {
                    return LocalDateTime.parse(value, formatter);
                }
                if (formatter == DateTimeFormatter.ISO_OFFSET_DATE_TIME) {
                    return OffsetDateTime.parse(value, formatter).toLocalDateTime();
                }
                return ZonedDateTime.parse(value, formatter).toLocalDateTime();
            } catch (DateTimeParseException ignored) {
                // Try the next supported format.
            }
        }

        return null;
    }
}
