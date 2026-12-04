package com.sni.bokaticowork.core.configuration;

import org.springframework.format.AnnotationFormatterFactory;
import org.springframework.format.Formatter;
import org.springframework.format.Parser;
import org.springframework.format.Printer;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;

/**
 * Parametres de requete de type {@link LocalDate} (04/12/2026) : le frontend envoie souvent un
 * instant ISO (2026-11-27T23:00:00.000Z, debut du 28/11 a Brazzaville) la ou le serveur attend une
 * date ; la requete partait en 400 TYPE_MISMATCH. Une date (2026-11-28) reste acceptee telle quelle ;
 * un instant ou une date-heure avec decalage est ramene au fuseau de l'application, puis a sa date ;
 * une date-heure sans decalage donne sa date. Un motif explicite ({@code @DateTimeFormat(pattern)})
 * est essaye en premier.
 */
public class FrontendLocalDateFormatterFactory implements AnnotationFormatterFactory<DateTimeFormat> {

    private final ZoneId zoneId;

    public FrontendLocalDateFormatterFactory(ZoneId zoneId) {
        this.zoneId = zoneId;
    }

    @Override
    public Set<Class<?>> getFieldTypes() {
        return Set.of(LocalDate.class);
    }

    @Override
    public Printer<?> getPrinter(DateTimeFormat annotation, Class<?> fieldType) {
        return formatter(annotation.pattern());
    }

    @Override
    public Parser<?> getParser(DateTimeFormat annotation, Class<?> fieldType) {
        return formatter(annotation.pattern());
    }

    /** Sans annotation : meme lecture tolerante. */
    public Formatter<LocalDate> formatter() {
        return formatter("");
    }

    private Formatter<LocalDate> formatter(String pattern) {
        return new Formatter<>() {
            @Override
            public LocalDate parse(String text, Locale locale) {
                return FrontendLocalDateFormatterFactory.this.parse(text, pattern);
            }

            @Override
            public String print(LocalDate value, Locale locale) {
                return StringUtils.hasText(pattern) ? value.format(DateTimeFormatter.ofPattern(pattern)) : value.toString();
            }
        };
    }

    LocalDate parse(String text, String pattern) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (StringUtils.hasText(pattern)) {
            try {
                return LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern));
            } catch (DateTimeParseException ignored) {
                // Lecture tolerante ci-dessous.
            }
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            // Pas une date simple.
        }
        try {
            return Instant.parse(value).atZone(zoneId).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // Pas un instant UTC.
        }
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(zoneId).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // Pas une date-heure avec decalage.
        }
        return LocalDateTime.parse(value).toLocalDate();
    }
}
