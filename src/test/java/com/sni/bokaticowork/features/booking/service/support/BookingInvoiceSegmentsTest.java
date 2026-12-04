package com.sni.bokaticowork.features.booking.service.support;

import com.sni.bokaticowork.features.booking.enums.BookingLineType;
import com.sni.bokaticowork.features.booking.model.Booking;
import com.sni.bokaticowork.features.booking.model.BookingLine;
import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;
import com.sni.bokaticowork.features.ressource.model.Resource;
import com.sni.bokaticowork.features.ressource.model.ResourcePricingRule;
import com.sni.bokaticowork.features.ressource.repository.repo.ResourcePricingRuleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Facture d'une reservation morceau par morceau (04/12/2026). */
class BookingInvoiceSegmentsTest {

    private static final LocalDateTime MONDAY = LocalDateTime.of(2026, 12, 7, 0, 0);
    private final Resource room = Resource.builder().id(1L).code("RES-SAL-1").name("Salle de réunion").build();

    private BookingPricingCalculator.Price price(LocalDateTime start, LocalDateTime end) {
        ResourcePricingRuleRepository repository = mock(ResourcePricingRuleRepository.class);
        when(repository.findAllActiveByResourceId(1L)).thenReturn(List.of(
                ResourcePricingRule.builder().id(1L).shortId(11L).resourceBookingUnit(ResourceBookingUnit.HOUR).price(15000)
                        .label("Tarif heures ouvrables").dayOfWeek(1).startsAt(LocalTime.of(8, 0)).endsAt(LocalTime.of(18, 0))
                        .priority(10).active(true).build(),
                ResourcePricingRule.builder().id(2L).shortId(12L).resourceBookingUnit(ResourceBookingUnit.DAY).price(105014)
                        .active(true).build(),
                ResourcePricingRule.builder().id(3L).shortId(13L).resourceBookingUnit(ResourceBookingUnit.HOUR).price(25000)
                        .label("Tarif permanent").active(true).build()));
        return BookingPricingCalculator.forRules(repository).calculate(room, start, end, 1, null, null);
    }

    private Booking booking(BookingPricingCalculator.Price price) {
        return Booking.builder().bookingNumber("BKG-1").resource(room).priceTrace(BookingPricingCalculator.trace(price)).build();
    }

    @Test
    @DisplayName("Lundi 8 h-20 h : deux lignes, 2 h au tarif ouvrable puis une journee, dont la somme est le montant facture")
    void aCombinationGivesOneLinePerSegment() {
        BookingPricingCalculator.Price price = price(MONDAY.withHour(8), MONDAY.withHour(20));

        List<BookingInvoiceSegments.Segment> segments = BookingInvoiceSegments.read(
                BookingInvoiceSegments.json(booking(price), List.of(), price.amount()), price.amount());

        assertThat(segments).hasSize(2);
        assertThat(segments.get(0).description()).isEqualTo("Salle de réunion, le 07/12 de 08:00 à 10:00 (Tarif heures ouvrables)");
        assertThat(segments.get(0).quantity()).isEqualByComparingTo("2");
        assertThat(segments.get(0).unit()).isEqualTo("h");
        assertThat(segments.get(0).unitPrice()).isEqualByComparingTo("15000");
        assertThat(segments.get(1).description()).isEqualTo("Salle de réunion, le 07/12 de 10:00 à 20:00");
        assertThat(segments.get(1).unit()).isEqualTo("journée");
        assertThat(segments.get(1).amount()).isEqualByComparingTo("105014");
    }

    @Test
    @DisplayName("Une remise de la reservation devient une ligne ; un montant qui ne correspond pas garde une seule ligne")
    void discountsAreLinesAndMismatchesFallBack() {
        BookingPricingCalculator.Price price = price(MONDAY.withHour(16), MONDAY.withHour(20));
        BookingLine discount = BookingLine.builder().lineType(BookingLineType.DISCOUNT).description("Remise fidélité")
                .amount(new BigDecimal("-5000")).build();

        List<BookingInvoiceSegments.Segment> segments = BookingInvoiceSegments.read(
                BookingInvoiceSegments.json(booking(price), List.of(discount), price.amount().subtract(new BigDecimal("5000"))),
                price.amount().subtract(new BigDecimal("5000")));

        assertThat(segments).extracting(BookingInvoiceSegments.Segment::amount)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("30000"), new BigDecimal("50000"), new BigDecimal("-5000"));
        assertThat(BookingInvoiceSegments.json(booking(price), List.of(), new BigDecimal("70000"))).isNull();
    }

    @Test
    @DisplayName("Un seul morceau : pas de detail, la facture garde sa ligne unique")
    void aSingleSegmentKeepsTheSingleLine() {
        BookingPricingCalculator.Price price = price(MONDAY.withHour(9), MONDAY.withHour(11));

        assertThat(BookingInvoiceSegments.json(booking(price), List.of(), price.amount())).isNull();
    }
}
