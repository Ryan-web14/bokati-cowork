package com.sni.bokaticowork.features.ressource.service.pricing;

import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Explication en francais d'un prix calcule par le moteur (04/12/2026) : pour chaque tranche, la
 * regle de base retenue (ou la deduction d'une autre unite), les ajustements et le calcul, puis le
 * cout de chaque unite possible. Destinee a l'affichage, telle quelle.
 */
public final class PriceExplanation {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private PriceExplanation() {
    }

    public static List<String> describe(PriceResult result) {
        if (result == null) {
            return List.of();
        }
        List<String> text = new ArrayList<>();
        if (result.lines() == null || result.lines().isEmpty()) {
            text.add("Aucun prix : la réservation est gratuite.");
        } else {
            for (PriceResult.Line line : result.lines()) {
                text.add(line(result, line));
            }
        }
        if (result.multiplier() > 1) {
            text.add("Multiplié par " + result.multiplier() + " (postes ou participants facturés).");
        }
        if (result.alternatives() != null && result.alternatives().size() > 1) {
            List<String> costs = new ArrayList<>();
            for (PriceResult.Alternative alternative : result.alternatives()) {
                costs.add((alternative.unit() == null ? "combinaison" : unitName(alternative.unit())) + " " + money(alternative.amount())
                        + (alternative.chosen() ? " (retenue)" : ""));
            }
            text.add("Unités comparées (une seule unité, ou combinaison d'heures et de forfaits), la moins chère est retenue : " + String.join(", ", costs) + ".");
        }
        text.add("Total : " + money(result.amount()) + ".");
        return List.copyOf(text);
    }

    private static String line(PriceResult result, PriceResult.Line line) {
        StringBuilder text = new StringBuilder(range(line.from(), line.to())).append(" : ")
                .append(quantity(line.unit() != null ? line.unit() : result.unit(), line.units())).append(" à ").append(money(line.unitPrice()))
                .append(" = ").append(money(line.amount())).append(". Base : ");
        if (StringUtils.hasText(line.baseRuleLabel())) {
            text.append(line.baseRuleLabel());
            if (line.baseRuleId() != null && !line.baseRuleLabel().contains("n° " + line.baseRuleId())) {
                text.append(" (règle n° ").append(line.baseRuleId()).append(")");
            }
        } else {
            text.append("règle n° ").append(line.baseRuleId());
        }
        text.append(".");
        if (line.adjustments() != null && !line.adjustments().isEmpty()) {
            List<String> adjustments = new ArrayList<>();
            for (PriceResult.Adjustment adjustment : line.adjustments()) {
                adjustments.add(adjustment(adjustment));
            }
            text.append(" Ajustements : ").append(String.join(", ", adjustments)).append(".");
        }
        return text.toString();
    }

    private static String adjustment(PriceResult.Adjustment adjustment) {
        int value = adjustment.value() == null ? 0 : adjustment.value();
        String effect = switch (adjustment.type()) {
            case "FIXED_PRICE" -> "prix fixe " + money(BigDecimal.valueOf(value));
            case "PERCENT_DELTA" -> (value < 0 ? "remise " : "majoration ") + signed(value) + " %";
            default -> (value < 0 ? "remise " : "majoration ") + signed(value) + " XAF";
        };
        String rule = StringUtils.hasText(adjustment.label()) ? "« " + adjustment.label() + " », règle n° " + adjustment.ruleId()
                : "règle n° " + adjustment.ruleId();
        return effect + " (" + rule + ")";
    }

    private static String range(String from, String to) {
        try {
            LocalDateTime start = LocalDateTime.parse(from);
            LocalDateTime end = LocalDateTime.parse(to);
            boolean sameDay = start.toLocalDate().equals(end.toLocalDate())
                    || (end.toLocalTime().equals(java.time.LocalTime.MIDNIGHT) && start.toLocalDate().plusDays(1).equals(end.toLocalDate()));
            return sameDay ? "De " + start.format(TIME) + " à " + end.format(TIME)
                    : "Du " + start.format(DATE_TIME) + " au " + end.format(DATE_TIME);
        } catch (RuntimeException ignored) {
            return "De " + from + " à " + to;
        }
    }

    private static String quantity(ResourceBookingUnit unit, BigDecimal units) {
        String count = number(units);
        boolean plural = units != null && units.compareTo(BigDecimal.ONE) > 0;
        return switch (unit == null ? ResourceBookingUnit.HOUR : unit) {
            case HOUR -> count + " h";
            case HALF_DAY -> count + (plural ? " demi-journées" : " demi-journée");
            case DAY -> count + (plural ? " journées" : " journée");
            case WEEK -> count + (plural ? " semaines" : " semaine");
            case MONTH -> count + " mois";
        };
    }

    private static String unitName(ResourceBookingUnit unit) {
        return switch (unit) {
            case HOUR -> "à l'heure";
            case HALF_DAY -> "à la demi-journée";
            case DAY -> "à la journée";
            case WEEK -> "à la semaine";
            case MONTH -> "au mois";
        };
    }

    private static String signed(int value) {
        return (value > 0 ? "+" : "") + number(BigDecimal.valueOf(value));
    }

    static String money(BigDecimal amount) {
        return number(amount) + " XAF";
    }

    private static String number(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.##", symbols);
        return format.format(value);
    }
}
