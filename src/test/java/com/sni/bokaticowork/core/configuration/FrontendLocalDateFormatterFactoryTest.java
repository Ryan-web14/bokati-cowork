package com.sni.bokaticowork.core.configuration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Parametres LocalDate envoyes en instant ISO par le frontend (04/12/2026). */
class FrontendLocalDateFormatterFactoryTest {

    private final FrontendLocalDateFormatterFactory factory = new FrontendLocalDateFormatterFactory(ZoneId.of("Africa/Brazzaville"));

    @RestController
    static class DatesController {
        @GetMapping("/dates")
        String dates(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                     @RequestParam(required = false) LocalDate day) {
            return from + "|" + to + "|" + day;
        }
    }

    private MockMvc mvc() {
        DefaultFormattingConversionService conversion = new DefaultFormattingConversionService();
        conversion.addFormatterForFieldAnnotation(factory);
        conversion.addFormatterForFieldType(LocalDate.class, factory.formatter());
        return MockMvcBuilders.standaloneSetup(new DatesController()).setConversionService(conversion).build();
    }

    @Test
    @DisplayName("Filtre mobile money du frontend : les instants de debut et de fin de journee donnent les dates locales")
    void instantsBecomeLocalDates() throws Exception {
        mvc().perform(get("/dates").param("from", "2026-11-27T23:00:00.000Z").param("to", "2026-12-04T22:59:59.999Z")
                        .param("day", "2026-12-04T10:00:00+01:00"))
                .andExpect(status().isOk())
                .andExpect(content().string("2026-11-28|2026-12-04|2026-12-04"));
    }

    @Test
    @DisplayName("Une date simple reste acceptee telle quelle")
    void plainDatesStillWork() throws Exception {
        mvc().perform(get("/dates").param("from", "2026-11-28").param("to", "2026-12-04"))
                .andExpect(status().isOk())
                .andExpect(content().string("2026-11-28|2026-12-04|null"));
    }

    @Test
    @DisplayName("Date-heure sans decalage, motif explicite et valeur vide")
    void otherForms() {
        assertThat(factory.parse("2026-12-04T15:00:00", "")).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(factory.parse("04/12/2026", "dd/MM/yyyy")).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(factory.parse("  ", "")).isNull();
    }

    @Test
    @DisplayName("Une valeur illisible est toujours refusee")
    void garbageIsRefused() throws Exception {
        mvc().perform(get("/dates").param("from", "hier")).andExpect(status().isBadRequest());
    }
}
