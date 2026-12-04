package com.sni.bokaticowork.features.booking.service.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sni.bokaticowork.features.booking.enums.BookingLineType;
import com.sni.bokaticowork.features.booking.model.Booking;
import com.sni.bokaticowork.features.booking.model.BookingLine;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Facture d'une reservation morceau par morceau (04/12/2026) : une ligne par morceau du prix (heures
 * au tarif d'un creneau, forfait, part d'un forfait), lue dans la trace du moteur, plus les remises
 * de la reservation. Rien (une seule ligne au total, comme avant) quand la somme des morceaux ne
 * donne pas exactement le montant facture : prix ajuste par l'equipe, couverture partielle.
 */
public final class BookingInvoiceSegments {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    /** Une ligne de facture. */
    public record Segment(String description, BigDecimal quantity, String unit, BigDecimal unitPrice, BigDecimal amount) {
    }

    private BookingInvoiceSegments() {
    }

    /** Lignes en JSON pour l'element facturable, ou nul s'il faut garder une seule ligne. */
    public static String json(Booking booking, List<BookingLine> bookingLines, BigDecimal billedAmount) {
        List<Segment> segments = segments(booking, bookingLines, billedAmount);
        if (segments.size() < 2) {
            return null;
        }
        ArrayNode array = MAPPER.createArrayNode();
        for (Segment segment : segments) {
            ObjectNode node = array.addObject();
            node.put("description", segment.description());
            node.put("quantity", segment.quantity());
            node.put("unit", segment.unit());
            node.put("unitPrice", segment.unitPrice());
            node.put("amount", segment.amount());
        }
        return array.toString();
    }

    /** Lit les lignes d'un element facturable ; vide si absentes, illisibles ou si leur somme differe du montant. */
    public static List<Segment> read(String json, BigDecimal amount) {
        if (!StringUtils.hasText(json) || amount == null) {
            return List.of();
        }
        try {
            List<Segment> segments = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (JsonNode node : MAPPER.readTree(json)) {
                Segment segment = new Segment(node.path("description").asText(), node.path("quantity").decimalValue(),
                        node.hasNonNull("unit") ? node.path("unit").asText() : null, node.path("unitPrice").decimalValue(),
                        node.path("amount").decimalValue());
                segments.add(segment);
                total = total.add(segment.amount());
            }
            return total.subtract(amount).abs().compareTo(TOLERANCE) <= 0 ? List.copyOf(segments) : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    static List<Segment> segments(Booking booking, List<BookingLine> bookingLines, BigDecimal billedAmount) {
        if (booking == null || billedAmount == null || !StringUtils.hasText(booking.getPriceTrace())
                || booking.getCoveredMinutes() != null || "APPLIED".equals(booking.getPriceAdjustmentStatus())) {
            return List.of();
        }
        try {
            JsonNode trace = MAPPER.readTree(booking.getPriceTrace());
            String resultUnit = trace.path("unit").asText(null);
            int multiplier = Math.max(1, trace.path("multiplier").asInt(1));
            String resource = booking.getResource() == null ? "Ressource" : booking.getResource().getName();
            List<Segment> segments = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (JsonNode line : trace.path("lines")) {
                String unit = line.hasNonNull("unit") ? line.path("unit").asText() : resultUnit;
                BigDecimal units = line.path("units").decimalValue();
                BigDecimal unitPrice = line.path("unitPrice").decimalValue();
                BigDecimal amount = line.path("amount").decimalValue().setScale(4, RoundingMode.HALF_UP);
                BigDecimal quantity = units.multiply(BigDecimal.valueOf(multiplier));
                StringBuilder description = new StringBuilder(resource).append(", ")
                        .append(range(line.path("from").asText(), line.path("to").asText()));
                String label = line.path("baseRuleLabel").asText("");
                if (StringUtils.hasText(label) && !label.startsWith("Prix de référence") && !label.startsWith("Déduit")) {
                    description.append(" (").append(label).append(")");
                }
                for (JsonNode adjustment : line.path("adjustments")) {
                    description.append(", ").append(adjustment(adjustment));
                }
                if (quantity.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP).subtract(amount).abs().compareTo(TOLERANCE) > 0) {
                    // Part d'un forfait (0,3333 journee) : quantite 1 au montant, la part dans le libelle.
                    description.append(", ").append(number(units)).append(" ").append(unitText(unit, units)).append(" à ")
                            .append(number(unitPrice)).append(" XAF");
                    segments.add(new Segment(description.toString(), BigDecimal.ONE, null, amount, amount));
                } else {
                    segments.add(new Segment(description.toString(), quantity.setScale(4, RoundingMode.HALF_UP), unitText(unit, quantity),
                            unitPrice.setScale(4, RoundingMode.HALF_UP), amount));
                }
                total = total.add(amount);
            }
            if (bookingLines != null) {
                for (BookingLine discount : bookingLines) {
                    if (discount.getLineType() == BookingLineType.DISCOUNT && discount.getAmount() != null && discount.getAmount().signum() != 0) {
                        segments.add(new Segment(StringUtils.hasText(discount.getDescription()) ? discount.getDescription() : "Remise",
                                BigDecimal.ONE, null, discount.getAmount(), discount.getAmount()));
                        total = total.add(discount.getAmount());
                    }
                }
            }
            return total.subtract(billedAmount).abs().compareTo(TOLERANCE) <= 0 ? List.copyOf(segments) : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String range(String from, String to) {
        try {
            LocalDateTime start = LocalDateTime.parse(from);
            LocalDateTime end = LocalDateTime.parse(to);
            if (start.toLocalDate().equals(end.toLocalDate()) || end.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)
                    && start.toLocalDate().plusDays(1).equals(end.toLocalDate())) {
                return "le " + start.format(DAY) + " de " + start.format(TIME) + " à " + end.format(TIME);
            }
            return "du " + start.format(DAY) + " " + start.format(TIME) + " au " + end.format(DAY) + " " + end.format(TIME);
        } catch (RuntimeException ex) {
            return from + " à " + to;
        }
    }

    private static String adjustment(JsonNode adjustment) {
        int value = adjustment.path("value").asInt(0);
        String type = adjustment.path("type").asText("");
        String sign = value > 0 ? "+" : "";
        return switch (type) {
            case "FIXED_PRICE" -> "prix fixe " + number(BigDecimal.valueOf(value)) + " XAF";
            case "PERCENT_DELTA" -> (value < 0 ? "remise " : "majoration ") + sign + value + " %";
            default -> (value < 0 ? "remise " : "majoration ") + sign + number(BigDecimal.valueOf(value)) + " XAF";
        };
    }

    private static String unitText(String unit, BigDecimal quantity) {
        boolean plural = quantity != null && quantity.compareTo(BigDecimal.ONE) > 0;
        if (unit == null) {
            return null;
        }
        return switch (unit) {
            case "HOUR" -> "h";
            case "HALF_DAY" -> plural ? "demi-journées" : "demi-journée";
            case "DAY" -> plural ? "journées" : "journée";
            case "WEEK" -> plural ? "semaines" : "semaine";
            case "MONTH" -> "mois";
            default -> unit;
        };
    }

    private static String number(BigDecimal value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.####", symbols).format(value == null ? BigDecimal.ZERO : value);
    }
}
