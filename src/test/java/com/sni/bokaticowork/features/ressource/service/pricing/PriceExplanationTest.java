package com.sni.bokaticowork.features.ressource.service.pricing;

import com.sni.bokaticowork.features.booking.dto.response.BookingAvailabilityResponse;
import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;
import com.sni.bokaticowork.features.ressource.enums.ResourcePriceAdjustmentType;
import com.sni.bokaticowork.features.ressource.model.Resource;
import com.sni.bokaticowork.features.ressource.model.ResourcePricingRule;
import com.sni.bokaticowork.features.ressource.repository.repo.ResourcePricingRuleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Detail du prix renvoye par la verification de disponibilite (04/12/2026). */
class PriceExplanationTest {

    private static final LocalDateTime FRIDAY = LocalDateTime.of(2026, 12, 4, 0, 0);
    private static final LocalDateTime SATURDAY = LocalDateTime.of(2026, 12, 12, 0, 0);
    private final Resource room = Resource.builder().id(1L).code("RES-SAL-1").build();
    private final List<ResourcePricingRule> rules = new ArrayList<>();

    /** La salle de l'exploitant : heure 15 000 le lundi 8 h-18 h, journee 105 014, +20 % le samedi 11 h-23 h. */
    private void operatorRoom() {
        rules.add(ResourcePricingRule.builder().id(1L).shortId(11L).resourceBookingUnit(ResourceBookingUnit.HOUR).price(15000)
                .label("Tarif heures ouvrables").dayOfWeek(1).startsAt(LocalTime.of(8, 0)).endsAt(LocalTime.of(18, 0)).priority(10)
                .active(true).build());
        rules.add(ResourcePricingRule.builder().id(2L).shortId(12L).resourceBookingUnit(ResourceBookingUnit.DAY).price(105014)
                .active(true).build());
        rules.add(ResourcePricingRule.builder().id(3L).shortId(13L).resourceBookingUnit(ResourceBookingUnit.HOUR).price(35000)
                .adjustmentType(ResourcePriceAdjustmentType.PERCENT_DELTA).adjustmentValue(20).daysOfWeek("6")
                .startsAt(LocalTime.of(11, 0)).endsAt(LocalTime.of(23, 0)).active(true).build());
    }

    private PriceResult price(LocalDateTime start, LocalDateTime end) {
        ResourcePricingRuleRepository repository = mock(ResourcePricingRuleRepository.class);
        when(repository.findAllActiveByResourceId(1L)).thenReturn(rules);
        return new ResourcePriceEngine(repository).price(room, start, end, 1, null,
                new PriceContext(Set.of("PUBLIC"), null, "TEAM", FRIDAY.minusDays(1)));
    }

    @Test
    @DisplayName("Vendredi 15 h-18 h : le detail dit que le prix horaire de reference s'applique hors de ses jours")
    void fridayHourIsExplainedAsTheReferencePrice() {
        operatorRoom();

        BookingAvailabilityResponse.PriceDetail detail = BookingAvailabilityResponse.PriceDetail.of(price(FRIDAY.withHour(15), FRIDAY.withHour(18)));

        assertThat(detail.lines()).singleElement().satisfies(line -> {
            assertThat(line.baseRuleId()).isEqualTo(11L);
            assertThat(line.unitPrice()).isEqualByComparingTo("15000");
            assertThat(line.adjustments()).isEmpty();
        });
        assertThat(detail.explanation().get(0))
                .isEqualTo("De 15:00 à 18:00 : 3 h à 15 000 XAF = 45 000 XAF. Base : Prix de référence « Tarif heures ouvrables »"
                        + " appliqué hors de ses jours ou heures : aucun prix ne couvre ce créneau (règle n° 11).");
        assertThat(detail.explanation()).anySatisfy(text -> assertThat(text).startsWith("Unités comparées"));
        assertThat(detail.explanation()).last().isEqualTo("Total : 45 000 XAF.");
    }

    @Test
    @DisplayName("Combinaison : chaque ligne dit son unite et l'alternative retenue est la combinaison")
    void aCombinationIsExplained() {
        operatorRoom();

        BookingAvailabilityResponse.PriceDetail detail = BookingAvailabilityResponse.PriceDetail.of(price(FRIDAY.withHour(8), FRIDAY.withHour(20)));

        // 2 h a 15000 puis une journee de 10 h (105014) : 135014 (12 h : 180000 ; deux journees : 210028).
        assertThat(detail.explanation().get(0)).startsWith("De 08:00 à 10:00 : 2 h à 15 000 XAF");
        assertThat(detail.explanation().get(1)).startsWith("De 10:00 à 20:00 : 1 journée à 105 014 XAF");
        assertThat(detail.explanation()).anySatisfy(text -> assertThat(text).contains("combinaison 135 014 XAF (retenue)"));
    }

    @Test
    @DisplayName("Samedi 12 h-14 h : le detail montre la majoration de +20 % et sa regle")
    void saturdaySurchargeIsExplained() {
        operatorRoom();

        BookingAvailabilityResponse.PriceDetail detail = BookingAvailabilityResponse.PriceDetail.of(price(SATURDAY.withHour(12), SATURDAY.withHour(14)));

        assertThat(detail.explanation().get(0)).contains("2 h à 18 000 XAF", "majoration +20 % (règle n° 13)");
    }

    @Test
    @DisplayName("Lundi 9 h-10 h : la regle horaire est nommee par son libelle et son numero")
    void aLabelledRuleIsNamed() {
        operatorRoom();

        BookingAvailabilityResponse.PriceDetail detail = BookingAvailabilityResponse.PriceDetail.of(
                price(LocalDateTime.of(2026, 12, 7, 9, 0), LocalDateTime.of(2026, 12, 7, 10, 0)));

        assertThat(detail.explanation().get(0)).isEqualTo("De 09:00 à 10:00 : 1 h à 15 000 XAF = 15 000 XAF. Base : Tarif heures ouvrables (règle n° 11).");
    }
}
