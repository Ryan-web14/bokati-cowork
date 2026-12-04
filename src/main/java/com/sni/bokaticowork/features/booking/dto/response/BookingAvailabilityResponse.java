package com.sni.bokaticowork.features.booking.dto.response;

import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record BookingAvailabilityResponse(
        String resourceCode,
        String resourceName,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        Integer durationMinutes,
        Integer quantity,
        boolean available,
        Integer remainingCapacity,
        ResourceBookingUnit bookingUnit,
        BigDecimal unitPrice,
        BigDecimal estimatedAmount,
        String currency,
        String message,
        /**
         * Creneau indisponible : plages occupees qui le chevauchent, chacune en entier (de son debut a
         * sa fin), avec les reservations en cause. Vide si le creneau est disponible.
         */
        List<OccupiedRange> occupiedRanges,
        /**
         * Detail du prix (04/12/2026) : d'ou vient le prix unitaire, tranche par tranche (regle de base
         * ou deduction d'une autre unite, ajustements), et le cout de chaque unite comparee. Nul si le
         * creneau est indisponible.
         */
        PriceDetail priceDetail
) {

    /**
     * Detail du prix.
     *
     * @param units        nombre d'unites facturees (heures fractionnees ou forfaits)
     * @param multiplier   quantite facturee (postes, ou participants pour une regle par participant)
     * @param lines        tranches : debut, fin, unites, prix d'une unite, regle de base (numero court et libelle), ajustements, montant
     * @param alternatives cout de chaque unite possible ; {@code chosen} marque l'unite retenue, la moins chere
     * @param explanation  la meme chose en phrases, a afficher telles quelles
     */
    public record PriceDetail(BigDecimal units, int multiplier,
                              List<com.sni.bokaticowork.features.ressource.service.pricing.PriceResult.Line> lines,
                              List<com.sni.bokaticowork.features.ressource.service.pricing.PriceResult.Alternative> alternatives,
                              List<String> explanation) {

        public static PriceDetail of(com.sni.bokaticowork.features.ressource.service.pricing.PriceResult result) {
            if (result == null) {
                return null;
            }
            return new PriceDetail(result.units(), result.multiplier(), result.lines(), result.alternatives(),
                    com.sni.bokaticowork.features.ressource.service.pricing.PriceExplanation.describe(result));
        }
    }

    /** Plage occupee : {@code BOOKED} (reservations), ou {@code UNAVAILABLE} (fermeture, option, creneau ferme). */
    public record OccupiedRange(LocalDateTime startedAt, LocalDateTime endedAt, String reason, List<String> bookingNumbers) {
    }

    public BookingAvailabilityResponse(String resourceCode, String resourceName, LocalDateTime startedAt, LocalDateTime endedAt,
                                       Integer durationMinutes, Integer quantity, boolean available, Integer remainingCapacity,
                                       ResourceBookingUnit bookingUnit, BigDecimal unitPrice, BigDecimal estimatedAmount, String currency,
                                       String message) {
        this(resourceCode, resourceName, startedAt, endedAt, durationMinutes, quantity, available, remainingCapacity, bookingUnit, unitPrice,
                estimatedAmount, currency, message, List.of(), null);
    }

    public BookingAvailabilityResponse(String resourceCode, String resourceName, LocalDateTime startedAt, LocalDateTime endedAt,
                                       Integer durationMinutes, Integer quantity, boolean available, Integer remainingCapacity,
                                       ResourceBookingUnit bookingUnit, BigDecimal unitPrice, BigDecimal estimatedAmount, String currency,
                                       String message, List<OccupiedRange> occupiedRanges) {
        this(resourceCode, resourceName, startedAt, endedAt, durationMinutes, quantity, available, remainingCapacity, bookingUnit, unitPrice,
                estimatedAmount, currency, message, occupiedRanges, null);
    }

    /** Meme reponse sans les numeros de reservation : le portail ne montre pas les reservations des autres. */
    public BookingAvailabilityResponse withoutBookingNumbers() {
        List<OccupiedRange> ranges = occupiedRanges == null ? List.of() : occupiedRanges.stream()
                .map(range -> new OccupiedRange(range.startedAt(), range.endedAt(), range.reason(), null)).toList();
        return new BookingAvailabilityResponse(resourceCode, resourceName, startedAt, endedAt, durationMinutes, quantity, available,
                remainingCapacity, bookingUnit, unitPrice, estimatedAmount, currency, message, ranges, priceDetail);
    }
}
