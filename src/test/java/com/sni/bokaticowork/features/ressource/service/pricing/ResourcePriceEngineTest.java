package com.sni.bokaticowork.features.ressource.service.pricing;

import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;
import com.sni.bokaticowork.features.ressource.enums.ResourcePriceAdjustmentType;
import com.sni.bokaticowork.features.ressource.model.Resource;
import com.sni.bokaticowork.features.ressource.model.ResourcePricingRule;
import com.sni.bokaticowork.features.ressource.model.ResourceType;
import com.sni.bokaticowork.features.ressource.repository.repo.ResourcePricingRuleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Lot R1 : moteur de prix unique des ressources. */
class ResourcePriceEngineTest {

    private static final LocalDateTime MONDAY = LocalDateTime.of(2026, 12, 7, 0, 0);
    private static final LocalDateTime SATURDAY = LocalDateTime.of(2026, 12, 12, 0, 0);
    private final Resource desk = Resource.builder().id(1L).code("RES-1").build();
    private final List<ResourcePricingRule> rules = new ArrayList<>();
    private long ids = 1;

    private ResourcePriceEngine engine() {
        ResourcePricingRuleRepository repository = mock(ResourcePricingRuleRepository.class);
        when(repository.findAllActiveByResourceId(1L)).thenReturn(rules);
        return new ResourcePriceEngine(repository);
    }

    private ResourcePricingRule base(ResourceBookingUnit unit, int price) {
        ResourcePricingRule rule = ResourcePricingRule.builder().id(ids).shortId(ids++).resourceBookingUnit(unit).price(price)
                .label(unit + " " + price).active(true).build();
        rules.add(rule);
        return rule;
    }

    private ResourcePricingRule adjust(ResourcePriceAdjustmentType type, int value) {
        ResourcePricingRule rule = ResourcePricingRule.builder().id(ids).shortId(ids++).resourceBookingUnit(ResourceBookingUnit.HOUR)
                .adjustmentType(type).adjustmentValue(value).label(type + " " + value).active(true).build();
        rules.add(rule);
        return rule;
    }

    private static PriceContext ctx(String... segments) {
        return new PriceContext(Set.of(segments), null, "TEAM", MONDAY.minusDays(1));
    }

    private PriceResult price(LocalDateTime start, LocalDateTime end, int quantity, PriceContext context) {
        return engine().price(desk, start, end, quantity, null, context);
    }

    @Test
    void peakHoursArePricedProRata() {
        base(ResourceBookingUnit.HOUR, 5000);
        ResourcePricingRule evening = adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, 20);
        evening.setStartsAt(LocalTime.of(18, 0));
        evening.setEndsAt(LocalTime.of(22, 0));

        PriceResult result = price(MONDAY.withHour(17), MONDAY.withHour(19), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("11000");
        assertThat(result.lines()).hasSize(2);
        assertThat(result.lines().get(1).adjustments()).singleElement().extracting(PriceResult.Adjustment::type).isEqualTo("PERCENT_DELTA");
    }

    @Test
    void theMostPreciseBaseWinsOnItsDays() {
        base(ResourceBookingUnit.HOUR, 5000);
        base(ResourceBookingUnit.HOUR, 7000).setDaysOfWeek("6,7");

        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("5000");
        assertThat(price(SATURDAY.withHour(9), SATURDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("7000");
    }

    @Test
    void segmentsDecideWhoGetsADiscount() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, -10).setCustomerSegment("MEMBER");

        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("MEMBER")).amount()).isEqualByComparingTo("9000");
        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("10000");
    }

    @Test
    void onlyStackableAdjustmentsAddUp() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.AMOUNT_DELTA, -1000).setPriority(1);
        adjust(ResourcePriceAdjustmentType.AMOUNT_DELTA, -3000).setPriority(0);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, -10).setStackable(true);

        // Meilleur non cumulable (priorite 1 : -1000) puis cumulable (-10 %) : (10000 - 1000) - 10 % = 8100.
        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("8100");
    }

    @Test
    void aFixedPriceReplacesTheBase() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.FIXED_PRICE, 4000).setPlanCode("PLAN-PRO");

        PriceContext subscriber = new PriceContext(Set.of("MEMBER", "SUBSCRIBER"), "PLAN-PRO", "PORTAL", MONDAY.minusDays(1));
        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(11), 1, subscriber).amount()).isEqualByComparingTo("8000");
        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(11), 1, ctx("MEMBER")).amount()).isEqualByComparingTo("20000");
    }

    @Test
    void aRoomIsRentedWholeUnlessPricedPerParticipant() {
        Resource room = Resource.builder().id(1L).code("SAL-1")
                .resourceType(ResourceType.builder().wholeResourceBooking(true).build()).build();
        base(ResourceBookingUnit.HOUR, 20000);
        PriceResult whole = engine().price(room, MONDAY.withHour(9), MONDAY.withHour(10), 6, null, ctx("PUBLIC"));
        assertThat(whole.amount()).isEqualByComparingTo("20000");

        rules.clear();
        base(ResourceBookingUnit.HOUR, 3000).setPerParticipant(true);
        PriceResult perHead = engine().price(room, MONDAY.withHour(9), MONDAY.withHour(10), 6, null, ctx("PUBLIC"));
        assertThat(perHead.amount()).isEqualByComparingTo("18000");
    }

    @Test
    void earlyBookingIsRewarded() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, -15).setMinLeadMinutes(7 * 24 * 60);
        LocalDateTime start = MONDAY.withHour(9);

        PriceContext early = new PriceContext(Set.of("PUBLIC"), null, null, start.minusDays(10));
        PriceContext late = new PriceContext(Set.of("PUBLIC"), null, null, start.minusDays(1));
        assertThat(price(start, start.plusHours(1), 1, early).amount()).isEqualByComparingTo("8500");
        assertThat(price(start, start.plusHours(1), 1, late).amount()).isEqualByComparingTo("10000");
    }

    @Test
    void aDeletedRuleIsIgnored() {
        base(ResourceBookingUnit.HOUR, 5000);
        base(ResourceBookingUnit.HOUR, 1).setDeleted(true);
        rules.get(1).setPriority(99);

        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("5000");
    }

    // ------------------------------------------------ 23/11/2026 : prix manquant et superpositions

    /** Configuration relevee sur la salle de l'exploitant : prix horaire le lundi 8 h-18 h, forfait journee, +20 % le samedi. */
    private void operatorRoom() {
        ResourcePricingRule weekday = base(ResourceBookingUnit.HOUR, 15000);
        weekday.setLabel("Tarif heures ouvrables");
        weekday.setDaysOfWeek("1");
        weekday.setStartsAt(LocalTime.of(8, 0));
        weekday.setEndsAt(LocalTime.of(18, 0));
        weekday.setPriority(10);
        base(ResourceBookingUnit.DAY, 105014);
        ResourcePricingRule saturday = adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, 20);
        saturday.setDaysOfWeek("6");
        saturday.setStartsAt(LocalTime.of(11, 0));
        saturday.setEndsAt(LocalTime.of(23, 0));
    }

    @Test
    @DisplayName("Samedi sans prix horaire du jour : prix horaire de reference (avant le 04/12 : journee ramenee a l'heure), puis majoration")
    void aMissingHourlyPriceUsesTheUnitReferenceAndTheSurchargeApplies() {
        operatorRoom();

        PriceResult result = price(SATURDAY.withHour(12), SATURDAY.withHour(14), 1, ctx("PUBLIC"));

        // 15000 (reference horaire) + 20 % = 18000 ; 2 h = 36000.
        assertThat(result.unit()).isEqualTo(ResourceBookingUnit.HOUR);
        assertThat(result.amount()).isEqualByComparingTo("36000");
        assertThat(result.lines()).singleElement().satisfies(line -> {
            assertThat(line.baseRuleLabel()).startsWith("Prix de référence");
            assertThat(line.adjustments()).singleElement().extracting(PriceResult.Adjustment::type).isEqualTo("PERCENT_DELTA");
        });
    }

    @Test
    @DisplayName("Unite sans aucun prix de base, seulement des ajustements : prix deduit d'une unite voisine")
    void aUnitWithAdjustmentsOnlyIsDerived() {
        base(ResourceBookingUnit.DAY, 100000);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, 10);

        PriceResult result = engine().price(desk, MONDAY.withHour(9), MONDAY.withHour(10), 1, ResourceBookingUnit.HOUR, ctx("PUBLIC"));

        // 100000 / 10 h = 10000, + 10 %.
        assertThat(result.amount()).isEqualByComparingTo("11000");
        assertThat(result.lines().get(0).baseRuleLabel()).startsWith("Déduit du prix à la journée");
    }

    @Test
    @DisplayName("Heure imposee un samedi : calculee au lieu d'etre refusee")
    void anImposedHourIsPricedOnSaturday() {
        operatorRoom();

        PriceResult result = engine().price(desk, SATURDAY.withHour(12), SATURDAY.withHour(14), 1, ResourceBookingUnit.HOUR, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("36000");
    }

    @Test
    @DisplayName("Lundi 17 h-19 h : heure ouvrable au tarif, heure suivante au prix de reference")
    void aBookingAcrossTheEndOfBusinessHoursIsSplit() {
        operatorRoom();

        PriceResult result = price(MONDAY.withHour(17), MONDAY.withHour(19), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("30000");
        assertThat(result.lines()).hasSize(2);
        assertThat(result.lines().get(0).baseRuleLabel()).isEqualTo("Tarif heures ouvrables");
        assertThat(result.lines().get(1).baseRuleLabel()).startsWith("Prix de référence");
    }

    // ------------------------------------------- 04/12/2026 : regle permanente, decoupage, combinaison

    /** Salle de l'exploitant au 04/12 : heure 25 000 permanente, 15 000 le lundi 8 h-18 h, 35 000 le samedi 11 h-23 h, journee 105 014. */
    private void operatorRoomWithPermanentPrice() {
        ResourcePricingRule weekday = base(ResourceBookingUnit.HOUR, 15000);
        weekday.setLabel("Tarif heures ouvrables");
        weekday.setDayOfWeek(1);
        weekday.setStartsAt(LocalTime.of(8, 0));
        weekday.setEndsAt(LocalTime.of(18, 0));
        weekday.setPriority(10);
        base(ResourceBookingUnit.DAY, 105014);
        base(ResourceBookingUnit.HOUR, 25000).setLabel("Tarif permanent");
        ResourcePricingRule saturday = base(ResourceBookingUnit.HOUR, 35000);
        saturday.setLabel("Samedi");
        saturday.setDaysOfWeek("6");
        saturday.setStartsAt(LocalTime.of(11, 0));
        saturday.setEndsAt(LocalTime.of(23, 0));
    }

    @Test
    @DisplayName("Vendredi 15 h-18 h : la regle permanente (25 000) et non la journee ramenee a l'heure")
    void thePermanentRuleAppliesOutsideSpecialSlots() {
        operatorRoomWithPermanentPrice();

        PriceResult result = price(MONDAY.minusDays(3).withHour(15), MONDAY.minusDays(3).withHour(18), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("75000");
        assertThat(result.lines()).singleElement().extracting(PriceResult.Line::baseRuleLabel).isEqualTo("Tarif permanent");
    }

    @Test
    @DisplayName("Lundi 16 h-20 h : deux heures au tarif ouvrable, deux heures au tarif permanent")
    void specialAndPermanentRulesAreMixed() {
        operatorRoomWithPermanentPrice();

        PriceResult result = price(MONDAY.withHour(16), MONDAY.withHour(20), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("80000");
        assertThat(result.lines()).extracting(PriceResult.Line::baseRuleLabel).containsExactly("Tarif heures ouvrables", "Tarif permanent");
    }

    @Test
    @DisplayName("Samedi 10 h-13 h : une heure permanente puis deux heures du samedi")
    void saturdaySpecialPriceStartsAtEleven() {
        operatorRoomWithPermanentPrice();

        PriceResult result = price(SATURDAY.withHour(10), SATURDAY.withHour(13), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("95000");
        assertThat(result.lines()).extracting(PriceResult.Line::baseRuleLabel).containsExactly("Tarif permanent", "Samedi");
    }

    @Test
    @DisplayName("Samedi 9 h-21 h : deux heures puis une journee de 10 h, moins cher que 12 heures ou une journee et deux heures")
    void hoursAndADayAreCombined() {
        operatorRoomWithPermanentPrice();

        PriceResult result = price(SATURDAY.withHour(9), SATURDAY.withHour(21), 1, ctx("PUBLIC"));

        // 2 h x 25000 + journee 105014 = 155014 (12 h : 400000 ; journee puis 2 h du samedi : 175014).
        assertThat(result.amount()).isEqualByComparingTo("155014");
        assertThat(result.lines()).extracting(PriceResult.Line::unit)
                .containsExactly(ResourceBookingUnit.HOUR, ResourceBookingUnit.DAY);
        assertThat(result.alternatives()).anySatisfy(alternative -> {
            assertThat(alternative.unit()).isNull();
            assertThat(alternative.chosen()).isTrue();
        });
    }

    @Test
    @DisplayName("Forfait journee decoupe : la part apres 14 h prend la majoration du samedi apres-midi")
    void aDayForfaitIsSlicedByItsRules() {
        base(ResourceBookingUnit.DAY, 100000);
        ResourcePricingRule afternoon = ResourcePricingRule.builder().id(ids).shortId(ids++).resourceBookingUnit(ResourceBookingUnit.DAY)
                .adjustmentType(ResourcePriceAdjustmentType.PERCENT_DELTA).adjustmentValue(20).daysOfWeek("6")
                .startsAt(LocalTime.of(14, 0)).label("Samedi apres-midi").active(true).build();
        rules.add(afternoon);

        PriceResult result = price(SATURDAY.withHour(9), SATURDAY.withHour(19), 1, ctx("PUBLIC"));

        // 5 h sur 10 a 100000, 5 h sur 10 a 120000 : 110000 (avant : 100000, prix du debut).
        assertThat(result.unit()).isEqualTo(ResourceBookingUnit.DAY);
        assertThat(result.amount()).isEqualByComparingTo("110000");
        assertThat(result.lines()).hasSize(2);
        assertThat(result.lines().get(1).adjustments()).singleElement().extracting(PriceResult.Adjustment::label).isEqualTo("Samedi apres-midi");
    }

    @Test
    @DisplayName("Majoration du samedi et remise membre se superposent ; avant, la plus prioritaire excluait l'autre")
    void aSurchargeAndADiscountBothApply() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, 20).setDaysOfWeek("6");
        ResourcePricingRule member = adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, -10);
        member.setCustomerSegment("MEMBER");

        // 10000 + 20 % = 12000, puis - 10 % = 10800.
        assertThat(price(SATURDAY.withHour(9), SATURDAY.withHour(10), 1, ctx("MEMBER")).amount()).isEqualByComparingTo("10800");
        assertThat(price(SATURDAY.withHour(9), SATURDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("12000");
    }

    @Test
    @DisplayName("Deux remises non cumulables de meme priorite : la plus avantageuse pour le client")
    void theBestDiscountForTheClientWins() {
        base(ResourceBookingUnit.HOUR, 10000);
        adjust(ResourcePriceAdjustmentType.PERCENT_DELTA, -10);
        adjust(ResourcePriceAdjustmentType.AMOUNT_DELTA, -1500);

        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("8500");
    }

    @Test
    @DisplayName("Creneau hors de tout prix, sans unite voisine : prix de reference de l'unite (avant : gratuit)")
    void anUncoveredSlotUsesTheReferencePrice() {
        ResourcePricingRule weekday = base(ResourceBookingUnit.HOUR, 15000);
        weekday.setDaysOfWeek("1");
        weekday.setStartsAt(LocalTime.of(8, 0));
        weekday.setEndsAt(LocalTime.of(18, 0));

        PriceResult result = price(SATURDAY.withHour(10), SATURDAY.withHour(11), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("15000");
        assertThat(result.lines().get(0).baseRuleLabel()).startsWith("Prix de référence");
    }

    @Test
    @DisplayName("Prix reserves aux membres : un client public n'est pas servi gratuitement, il est refuse avec la marche a suivre")
    void pricesForOthersOnlyAreRefusedNotFree() {
        base(ResourceBookingUnit.HOUR, 8000).setCustomerSegment("MEMBER");

        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("MEMBER")).amount()).isEqualByComparingTo("8000");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")))
                .isInstanceOf(com.sni.bokaticowork.core.exception.customs.BadRequestException.class)
                .hasMessageContaining("ajoutez un prix de base général");
    }

    @Test
    @DisplayName("Une ressource sans aucun prix reste gratuite")
    void aResourceWithoutPricesIsFree() {
        assertThat(price(MONDAY.withHour(9), MONDAY.withHour(10), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("0");
    }

    @Test
    void aMultiDayBookingCountsOneDayPerCalendarDay() {
        base(ResourceBookingUnit.DAY, 30000);

        PriceResult result = price(MONDAY.withHour(8), MONDAY.plusDays(1).withHour(18), 1, ctx("PUBLIC"));

        assertThat(result.unit()).isEqualTo(ResourceBookingUnit.DAY);
        assertThat(result.units()).isEqualByComparingTo(BigDecimal.valueOf(2));
        assertThat(result.amount()).isEqualByComparingTo("60000");
    }

    // ---------------------------------------------------- 04/12/2026 : pas et parametres

    private ResourcePriceEngine engineWith(java.util.Map<String, String> values) {
        ResourcePriceEngine engine = engine();
        com.sni.bokaticowork.core.settings.platform.PlatformSettings settings = org.mockito.Mockito.mock(
                com.sni.bokaticowork.core.settings.platform.PlatformSettings.class, invocation -> {
                    String key = invocation.getArgument(0);
                    Object fallback = invocation.getArguments().length > 1 ? invocation.getArgument(1) : null;
                    if (!values.containsKey(key)) {
                        return fallback;
                    }
                    String value = values.get(key);
                    return switch (invocation.getMethod().getName()) {
                        case "bool" -> Boolean.parseBoolean(value);
                        case "integer" -> Integer.parseInt(value);
                        default -> value;
                    };
                });
        engine.setSettings(settings);
        return engine;
    }

    @Test
    @DisplayName("Lundi 8 h-20 h : deux heures au tarif ouvrable puis une journee de 10 h a 20 h (135 014), la journee commence a une heure pleine")
    void aForfaitCanStartOnAnyFullHour() {
        operatorRoomWithPermanentPrice();

        PriceResult result = price(MONDAY.withHour(8), MONDAY.withHour(20), 1, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("135014");
        assertThat(result.lines()).extracting(PriceResult.Line::unit).containsExactly(ResourceBookingUnit.HOUR, ResourceBookingUnit.DAY);
        assertThat(result.lines().get(1).from()).isEqualTo("2026-12-07T10:00");
    }

    @Test
    @DisplayName("Parametres : sans combinaison, une seule unite (12 h a l'heure, 200 000)")
    void combinationCanBeTurnedOff() {
        operatorRoomWithPermanentPrice();

        PriceResult result = engineWith(java.util.Map.of("app.resources.pricing.combine-units", "false"))
                .price(desk, MONDAY.withHour(8), MONDAY.withHour(20), 1, null, ctx("PUBLIC"));

        assertThat(result.amount()).isEqualByComparingTo("200000");
        assertThat(result.alternatives()).noneMatch(alternative -> alternative.unit() == null);
    }

    @Test
    @DisplayName("Parametres : sans decoupage, la journee est au prix de son debut ; avec la journee ramenee a l'heure d'abord")
    void slicingAndFallbackOrderAreSettings() {
        base(ResourceBookingUnit.DAY, 100000);
        rules.add(ResourcePricingRule.builder().id(ids).shortId(ids++).resourceBookingUnit(ResourceBookingUnit.DAY)
                .adjustmentType(ResourcePriceAdjustmentType.PERCENT_DELTA).adjustmentValue(20).daysOfWeek("6")
                .startsAt(LocalTime.of(14, 0)).label("Samedi apres-midi").active(true).build());

        assertThat(engineWith(java.util.Map.of("app.resources.pricing.slice-forfaits", "false"))
                .price(desk, SATURDAY.withHour(9), SATURDAY.withHour(19), 1, null, ctx("PUBLIC")).amount()).isEqualByComparingTo("100000");

        rules.clear();
        operatorRoom();
        PriceResult derived = engineWith(java.util.Map.of("app.resources.pricing.missing-price-order", "DERIVED_FIRST"))
                .price(desk, SATURDAY.withHour(12), SATURDAY.withHour(14), 1, null, ctx("PUBLIC"));
        assertThat(derived.amount()).isEqualByComparingTo("25203.36");
    }

    // ------------------------------------------- 04/12/2026 : duree des forfaits et choix de l'unite

    private static final LocalDateTime FRIDAY = LocalDateTime.of(2026, 12, 4, 0, 0);

    @Test
    @DisplayName("Journee reservee a 8 h et plus : 7 h a l'heure (175 000), 8 h en journee (105 014) ; le prix de reference respecte la duree")
    void aMinimumDurationKeepsTheDayForLongBookings() {
        operatorRoomWithPermanentPrice();
        rules.stream().filter(rule -> rule.getResourceBookingUnit() == ResourceBookingUnit.DAY)
                .forEach(rule -> rule.setMinDurationMinutes(480));

        assertThat(price(FRIDAY.withHour(9), FRIDAY.withHour(16), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("175000");
        assertThat(price(FRIDAY.withHour(9), FRIDAY.withHour(17), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("105014");
    }

    @Test
    @DisplayName("Choix de l'unite : CHEAPEST par defaut (7 h en journee), DURATION (7 h et 8 h a l'heure, 12 h en journee et deux heures)")
    void theUnitCanFollowTheDuration() {
        operatorRoomWithPermanentPrice();

        assertThat(price(FRIDAY.withHour(9), FRIDAY.withHour(16), 1, ctx("PUBLIC")).amount()).isEqualByComparingTo("105014");

        ResourcePriceEngine duration = engineWith(java.util.Map.of("app.resources.pricing.unit-choice", "DURATION"));
        PriceResult seven = duration.price(desk, FRIDAY.withHour(9), FRIDAY.withHour(16), 1, null, ctx("PUBLIC"));
        assertThat(seven.unit()).isEqualTo(ResourceBookingUnit.HOUR);
        assertThat(seven.amount()).isEqualByComparingTo("175000");
        assertThat(seven.alternatives()).anySatisfy(alternative -> {
            assertThat(alternative.unit()).isEqualTo(ResourceBookingUnit.DAY);
            assertThat(alternative.chosen()).isFalse();
        });
        assertThat(duration.price(desk, FRIDAY.withHour(9), FRIDAY.withHour(17), 1, null, ctx("PUBLIC")).amount())
                .isEqualByComparingTo("200000");
        assertThat(duration.price(desk, FRIDAY.withHour(8), FRIDAY.withHour(20), 1, null, ctx("PUBLIC")).amount())
                .isEqualByComparingTo("155014");
    }
}
