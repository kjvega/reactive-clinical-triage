package com.vidacruz.triage.reports;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Includes {@code from} and excludes {@code to}. */
record ReportRange(Instant from, Instant to) {

    private static final DateTimeFormatter ISO_DATE_WITH_OPTIONAL_TIME = new DateTimeFormatterBuilder()
            .append(DateTimeFormatter.ISO_LOCAL_DATE)
            .optionalStart().appendLiteral('T').append(DateTimeFormatter.ISO_LOCAL_TIME)
            .optionalStart().appendOffsetId()
            .toFormatter(Locale.ROOT);

    private static final Duration MAX_LENGTH = Duration.ofDays(366);

    ReportRange {
        if (!from.isBefore(to)) {
            throw new InvalidReportRangeException("hasta", "debe ser posterior a desde");
        }
        if (Duration.between(from, to).compareTo(MAX_LENGTH) > 0) {
            throw new InvalidReportRangeException("hasta", "debe estar a un máximo de 366 días de desde");
        }
    }

    /**
     * Accepts ISO 8601 dates and date-times, in UTC if they have no offset. A final date without a time
     * includes that whole day.
     */
    static ReportRange parse(String from, String to) {
        return new ReportRange(parse("desde", from, 0), parse("hasta", to, 1));
    }

    private static Instant parse(String field, String value, int daysToAddToDates) {
        try {
            var parsed = ISO_DATE_WITH_OPTIONAL_TIME
                    .parseBest(value, OffsetDateTime::from, LocalDateTime::from, LocalDate::from);
            if (parsed instanceof OffsetDateTime dateTime) {
                return dateTime.toInstant();
            }
            if (parsed instanceof LocalDateTime dateTime) {
                return dateTime.toInstant(ZoneOffset.UTC);
            }
            return ((LocalDate) parsed).plusDays(daysToAddToDates).atStartOfDay().toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException error) {
            throw new InvalidReportRangeException(
                    field, "debe ser una fecha ISO 8601, por ejemplo 2026-12-24 o 2026-12-24T08:00:00Z");
        }
    }
}
