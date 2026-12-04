package com.sni.bokaticowork.features.ressource.service.pricing;

import com.sni.bokaticowork.core.exception.customs.BadRequestException;
import com.sni.bokaticowork.core.settings.platform.PlatformSettings;
import com.sni.bokaticowork.features.ressource.enums.ResourceBookingUnit;
import com.sni.bokaticowork.features.ressource.enums.ResourcePriceAdjustmentType;
import com.sni.bokaticowork.features.ressource.model.Resource;
import com.sni.bokaticowork.features.ressource.model.ResourcePricingRule;
import com.sni.bokaticowork.features.ressource.repository.repo.ResourcePricingRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Lot R1 : seul calcul du prix d'une ressource. Reservation, verification de disponibilite,
 * suggestions, devis, apercu, portail et catalogue l'appellent : un devis annonce ce qui sera facture.
 *
 * <ol>
 *   <li>Regle de base d'une unite (sans ajustement) : la plus prioritaire, puis la plus precise
 *   (le plus de conditions), puis la plus recente, parmi celles qui s'appliquent.</li>
 *   <li>Prix de base manquant a un instant (23/11/2026) : quand aucune regle de base de l'unite ne
 *   couvre ce moment (un prix horaire pose pour le lundi seulement, reservation un samedi), il est
 *   deduit d'une unite voisine au prorata (journee de 10 h ramenee a l'heure, demi-journee, heure
 *   multipliee). Les ajustements de l'unite s'appliquent ensuite. Avant, le calcul de toute
 *   l'unite etait abandonne et ses ajustements perdus.</li>
 *   <li>Ajustements superposes (23/11/2026) : un prix fixe remplace la base (le plus prioritaire) ;
 *   puis les majorations (ecart positif) : la plus prioritaire des non cumulables et toutes les
 *   cumulables ; puis les remises (ecart negatif) : parmi les non cumulables la plus prioritaire
 *   et, a priorite egale, la plus avantageuse pour le client, et toutes les cumulables. Une
 *   majoration et une remise ne s'excluent jamais. Pourcentage en decimal ; jamais sous zero.</li>
 *   <li>Conditions d'une regle, toutes facultatives : validite, jours, plage horaire, segment de
 *   client, plan d'abonnement, participants, duree, delai avant le debut (anticipe, dernier
 *   moment), canal.</li>
 *   <li>Regle permanente par unite (04/12/2026) : une regle de base sans jour ni heure vaut tout le
 *   temps ; les regles speciales (jours, heures) la remplacent sur leurs creneaux. Hors creneau et
 *   sans regle permanente, le prix de reference de l'unite (sa regle la plus generale) passe avant
 *   la deduction d'une autre unite.</li>
 *   <li>Decoupage (04/12/2026) : la reservation est decoupee en tranches (minuit et bornes horaires
 *   de toutes les regles). A l'heure, chaque tranche prend son prix. Un forfait (demi-journee,
 *   journee) est decoupe de meme : chaque tranche paie sa part du forfait, au prix et aux
 *   ajustements de son creneau (avant : tout le forfait au prix du debut).</li>
 *   <li>Combinaison (04/12/2026) : sur chaque jour, le moteur cherche la suite d'heures et de
 *   forfaits la moins chere (une demi-journee puis une heure, une journee puis deux heures) ; elle
 *   est comparee a chaque unite seule, a la semaine et au mois. Unite imposee par l'equipe : elle
 *   seule.</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class ResourcePriceEngine {

    static final String HALF_DAY_HOURS = "app.resources.pricing.half-day-hours";
    static final String DAY_HOURS = "app.resources.pricing.day-hours";
    /** Combinaison d'heures et de forfaits (04/12/2026), active par defaut. */
    static final String COMBINE_UNITS = "app.resources.pricing.combine-units";
    /** Decoupage des forfaits aux bornes des regles (04/12/2026), actif par defaut. */
    static final String SLICE_FORFAITS = "app.resources.pricing.slice-forfaits";
    /** Prix manquant : UNIT_REFERENCE_FIRST (defaut, prix de reference de l'unite) ou DERIVED_FIRST (unite voisine d'abord). */
    static final String MISSING_PRICE_ORDER = "app.resources.pricing.missing-price-order";
    /** Pas, en minutes, auquel un forfait peut commencer dans une combinaison (60 par defaut). */
    static final String FORFAIT_START_STEP = "app.resources.pricing.forfait-start-step-minutes";
    /** Choix de l'unite (04/12/2026) : CHEAPEST (defaut, la moins chere pour le client) ou DURATION (celle de la duree). */
    static final String UNIT_CHOICE = "app.resources.pricing.unit-choice";
    private static final String CURRENCY = "XAF";
    private static final List<ResourceBookingUnit> ORDER = List.of(ResourceBookingUnit.HOUR, ResourceBookingUnit.HALF_DAY,
            ResourceBookingUnit.DAY, ResourceBookingUnit.WEEK, ResourceBookingUnit.MONTH);

    private final ResourcePricingRuleRepository ruleRepository;

    /** Lot R5a : jours feries ; les feries nationaux seuls tant que le calendrier n'est pas branche (tests). */
    private java.util.function.Predicate<LocalDate> holidays =
            com.sni.bokaticowork.features.ressource.service.support.CongoHolidays::isHoliday;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setCalendarDays(com.sni.bokaticowork.features.ressource.service.support.ResourceCalendarDays calendarDays) {
        if (calendarDays != null) {
            this.holidays = calendarDays::isHoliday;
        }
    }
    private PlatformSettings settings;

    @Autowired(required = false)
    void setSettings(PlatformSettings settings) {
        this.settings = settings;
    }

    /** Duree d'une demi-journee (5 h par defaut, decision D2). */
    public long halfDayMinutes() {
        return 60L * (settings == null ? 5 : Math.max(1, settings.integer(HALF_DAY_HOURS, 5)));
    }

    /** Duree d'une journee (10 h par defaut, decision D2). */
    public long dayMinutes() {
        return 60L * (settings == null ? 10 : Math.max(1, settings.integer(DAY_HOURS, 10)));
    }

    boolean combineUnits() {
        return settings == null || settings.bool(COMBINE_UNITS, true);
    }

    boolean sliceForfaits() {
        return settings == null || settings.bool(SLICE_FORFAITS, true);
    }

    boolean derivedFirst() {
        return settings != null && "DERIVED_FIRST".equalsIgnoreCase(settings.text(MISSING_PRICE_ORDER, "UNIT_REFERENCE_FIRST"));
    }

    boolean unitOfDuration() {
        return settings != null && "DURATION".equalsIgnoreCase(settings.text(UNIT_CHOICE, "CHEAPEST"));
    }

    long forfaitStartStep() {
        return settings == null ? 60 : Math.max(15, settings.integer(FORFAIT_START_STEP, 60));
    }

    public PriceResult price(Resource resource, LocalDateTime start, LocalDateTime end, int quantity,
                             ResourceBookingUnit forcedUnit, PriceContext context) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new BadRequestException("La fin doit suivre le début");
        }
        PriceContext ctx = context == null ? PriceContext.anonymous() : context;
        List<ResourcePricingRule> rules = ruleRepository.findAllActiveByResourceId(resource.getId()).stream()
                .filter(rule -> !Boolean.TRUE.equals(rule.getDeleted()))
                .toList();
        int participants = Math.max(1, quantity);
        long minutes = Duration.between(start, end).toMinutes();

        if (forcedUnit != null) {
            Candidate forced = cost(resource, rules, forcedUnit, start, end, participants, minutes, ctx, true);
            if (forced == null) {
                throw new BadRequestException("La ressource " + resource.getCode() + " n'a aucun prix de base en " + forcedUnit
                        + " applicable à ce créneau · créez-le avant d'imposer cette unité, ou laissez le calcul automatique.");
            }
            return forced.result(List.of(new PriceResult.Alternative(forcedUnit, forced.amount, true)));
        }

        Map<ResourceBookingUnit, Candidate> candidates = new EnumMap<>(ResourceBookingUnit.class);
        for (ResourceBookingUnit unit : ORDER) {
            Candidate candidate = DAY_UNITS.contains(unit)
                    ? combine(resource, rules, java.util.EnumSet.of(unit), start, end, participants, minutes, ctx)
                    : cost(resource, rules, unit, start, end, participants, minutes, ctx, false);
            if (candidate != null) {
                candidates.put(unit, candidate);
            }
        }
        Candidate mixed = combineUnits() ? combine(resource, rules, DAY_UNITS, start, end, participants, minutes, ctx) : null;
        if (mixed != null && !mixed.mixed) {
            mixed = null;
        }
        if (candidates.isEmpty()) {
            // Une ressource sans aucun prix de base est gratuite. Une ressource qui en a, mais dont
            // aucun ne vise ce client ou ce creneau, n'est pas gratuite pour autant : on refuse.
            if (rules.stream().anyMatch(ResourcePriceEngine::isBase)) {
                throw new BadRequestException("Aucun prix de la ressource " + resource.getCode()
                        + " ne s'applique à ce client pour ce créneau (prix réservés à d'autres clients, segments ou plans) ·"
                        + " ajoutez un prix de base général, ou un prix pour ce client.");
            }
            return PriceResult.free(ResourceBookingUnit.HOUR, multiplier(resource, null, participants));
        }
        ResourceBookingUnit intended = intended(minutes);
        List<Candidate> all = new ArrayList<>(candidates.values());
        if (mixed != null) {
            all.add(mixed);
        }
        Candidate cheapest = all.stream()
                .min(Comparator.comparing((Candidate c) -> c.amount)
                        .thenComparing(c -> c.mixed ? 1 : 0)
                        .thenComparing(c -> c.unit == intended ? 0 : 1)
                        .thenComparing(c -> ORDER.indexOf(c.unit)))
                .orElseThrow();
        // Unite de la duree (parametre unit-choice = DURATION) : moins d'une demi-journee ou entre
        // demi-journee et journee a l'heure, une demi-journee exacte en demi-journee, une journee ou
        // plus en journee ; a partir d'une journee, la combinaison (une journee et deux heures) reste
        // permise si elle est moins chere. Sans prix dans cette unite : la moins chere.
        Candidate exact = unitOfDuration() ? candidates.get(intended) : null;
        Candidate best = exact == null ? cheapest
                : minutes >= dayMinutes() && mixed != null && mixed.amount.compareTo(exact.amount) < 0 ? mixed : exact;
        List<PriceResult.Alternative> alternatives = all.stream()
                .map(c -> new PriceResult.Alternative(c.mixed ? null : c.unit, c.amount, c == best))
                .toList();
        return best.result(alternatives);
    }

    /**
     * Prix de base d'affichage (catalogue) : regle de base de la plus petite unite qui en a une,
     * pour un client public, aujourd'hui, sans ajustement.
     */
    public Optional<ResourcePricingRule> listPriceRule(Resource resource) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Africa/Brazzaville"));
        List<ResourcePricingRule> rules = ruleRepository.findAllActiveByResourceId(resource.getId()).stream()
                .filter(rule -> !Boolean.TRUE.equals(rule.getDeleted())).toList();
        for (ResourceBookingUnit unit : ORDER) {
            Optional<ResourcePricingRule> base = rules.stream()
                    .filter(rule -> unit == rule.getResourceBookingUnit() && isBase(rule))
                    .filter(rule -> validOn(rule, now.toLocalDate()))
                    .filter(rule -> !StringUtils.hasText(rule.getCustomerSegment()) || "PUBLIC".equalsIgnoreCase(rule.getCustomerSegment()))
                    .min(PRIORITY_ORDER.reversed().thenComparing(ResourcePriceEngine::specificity));
            if (base.isPresent()) {
                return base;
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ calcul d'une unite

    private final class Candidate {
        final ResourceBookingUnit unit;
        final BigDecimal units;
        final int multiplier;
        final BigDecimal amount;
        final List<PriceResult.Line> lines;
        /** Combinaison de plusieurs unites (heures et forfaits). */
        final boolean mixed;

        Candidate(ResourceBookingUnit unit, BigDecimal units, int multiplier, BigDecimal amount, List<PriceResult.Line> lines) {
            this(unit, units, multiplier, amount, lines, false);
        }

        Candidate(ResourceBookingUnit unit, BigDecimal units, int multiplier, BigDecimal amount, List<PriceResult.Line> lines,
                  boolean mixed) {
            this.unit = unit;
            this.units = units;
            this.multiplier = multiplier;
            this.amount = amount;
            this.lines = lines;
            this.mixed = mixed;
        }

        PriceResult result(List<PriceResult.Alternative> alternatives) {
            BigDecimal divisor = units.multiply(BigDecimal.valueOf(Math.max(1, multiplier)));
            BigDecimal unitPrice = divisor.signum() == 0 ? BigDecimal.ZERO : amount.divide(divisor, 4, RoundingMode.HALF_UP);
            return new PriceResult(unit, unitPrice, units, multiplier, amount, CURRENCY, lines, alternatives);
        }
    }

    private Candidate cost(Resource resource, List<ResourcePricingRule> rules, ResourceBookingUnit unit, LocalDateTime start,
                           LocalDateTime end, int participants, long minutes, PriceContext ctx, boolean imposed) {
        // Une unite est tarifee si elle porte au moins une regle (prix ou ajustement) ; son prix de
        // base manquant a un instant est alors deduit d'une unite voisine. Une unite sans aucune regle
        // n'est jamais inventee, meme imposee : on facturerait autre chose que ce qui a ete demande.
        if (rules.stream().noneMatch(rule -> unit == rule.getResourceBookingUnit())) {
            return null;
        }
        if (DAY_UNITS.contains(unit) && unit != ResourceBookingUnit.HOUR) {
            // Forfait impose : un seul forfait sur toute la reservation, decoupe par creneau.
            Segment forfait = forfait(resource, rules, bounds(rules, start, end), unit, start, end, start, minutes, participants, ctx);
            if (forfait == null) {
                return null;
            }
            return new Candidate(unit, BigDecimal.ONE.setScale(4), forfait.multiplier(), forfait.amount().setScale(4, RoundingMode.HALF_UP),
                    forfait.lines());
        }
        if (unit != ResourceBookingUnit.HOUR) {
            Rate rate = rate(rules, unit, start, start, minutes, participants, ctx);
            if (rate == null) {
                return null;
            }
            BigDecimal count = forfaitCount(unit, start, end, minutes, imposed);
            int multiplier = multiplier(resource, rate.base, participants);
            BigDecimal amount = rate.value.multiply(count).multiply(BigDecimal.valueOf(multiplier)).setScale(4, RoundingMode.HALF_UP);
            return new Candidate(unit, count, multiplier, amount,
                    List.of(new PriceResult.Line(start.toString(), end.toString(), count, rate.value, rate.base.getShortId(),
                            rate.label, rate.adjustments, amount)));
        }
        // A l'heure : tranches aux bornes des regles et a minuit, prix au prorata.
        List<LocalDateTime> bounds = bounds(rules, start, end);
        List<PriceResult.Line> lines = new ArrayList<>();
        BigDecimal amount = BigDecimal.ZERO;
        int multiplier = 1;
        for (int i = 0; i + 1 < bounds.size(); i++) {
            LocalDateTime a = bounds.get(i);
            LocalDateTime b = bounds.get(i + 1);
            Rate rate = rate(rules, unit, a, start, minutes, participants, ctx);
            if (rate == null) {
                return null;
            }
            multiplier = multiplier(resource, rate.base, participants);
            BigDecimal hours = BigDecimal.valueOf(Duration.between(a, b).toMinutes()).divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
            BigDecimal lineAmount = rate.value.multiply(hours).multiply(BigDecimal.valueOf(multiplier)).setScale(4, RoundingMode.HALF_UP);
            PriceResult.Line previous = lines.isEmpty() ? null : lines.get(lines.size() - 1);
            if (previous != null && Objects.equals(previous.baseRuleId(), rate.base.getShortId())
                    && previous.unitPrice().compareTo(rate.value) == 0 && previous.adjustments().equals(rate.adjustments)) {
                lines.set(lines.size() - 1, new PriceResult.Line(previous.from(), b.toString(), previous.units().add(hours),
                        previous.unitPrice(), previous.baseRuleId(), previous.baseRuleLabel(), previous.adjustments(),
                        previous.amount().add(lineAmount)));
            } else {
                lines.add(new PriceResult.Line(a.toString(), b.toString(), hours, rate.value, rate.base.getShortId(),
                        rate.label, rate.adjustments, lineAmount));
            }
            amount = amount.add(lineAmount);
        }
        BigDecimal hours = BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
        return new Candidate(unit, hours, multiplier, amount.setScale(4, RoundingMode.HALF_UP), List.copyOf(lines));
    }

    /** Nombre de forfaits : un seul quand l'equipe impose l'unite ; sur plusieurs jours, un par jour touche. */
    BigDecimal forfaitCount(ResourceBookingUnit unit, LocalDateTime start, LocalDateTime end, long minutes, boolean imposed) {
        if (imposed) {
            return BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
        }
        long days = ChronoUnit.DAYS.between(start.toLocalDate(), end.minusNanos(1).toLocalDate()) + 1;
        long count = switch (unit) {
            case HALF_DAY -> days > 1 ? 2 * days : ceil(minutes, halfDayMinutes());
            case DAY -> days > 1 ? days : ceil(minutes, dayMinutes());
            case WEEK -> Math.max(1, ceil(days, 7));
            case MONTH -> {
                long months = ChronoUnit.MONTHS.between(start, end);
                yield Math.max(1, months + (start.plusMonths(months).isBefore(end) ? 1 : 0));
            }
            case HOUR -> ceil(minutes, 60);
        };
        return BigDecimal.valueOf(Math.max(1, count)).setScale(4, RoundingMode.HALF_UP);
    }

    private ResourceBookingUnit intended(long minutes) {
        if (minutes >= 43200) return ResourceBookingUnit.MONTH;
        if (minutes >= 10080) return ResourceBookingUnit.WEEK;
        if (minutes >= dayMinutes()) return ResourceBookingUnit.DAY;
        if (minutes == halfDayMinutes()) return ResourceBookingUnit.HALF_DAY;
        return ResourceBookingUnit.HOUR;
    }

    /** On loue une salle entiere, pas un siege ; une regle « par participant » multiplie toujours. */
    private static int multiplier(Resource resource, ResourcePricingRule base, int participants) {
        if (base != null && Boolean.TRUE.equals(base.getPerParticipant())) {
            return participants;
        }
        return resource != null && resource.isWholeResourceBooking() ? 1 : participants;
    }

    // ------------------------------------------------------------------ regles

    /** Prix d'un instant : regle de base retenue (ou source de la deduction), valeur, ajustements, libelle de la ligne. */
    private record Rate(ResourcePricingRule base, BigDecimal value, List<PriceResult.Adjustment> adjustments, String label) {
    }

    /** Base deduite d'une unite voisine. */
    private record Derived(ResourcePricingRule source, BigDecimal value, String label) {
    }

    private static final Comparator<ResourcePricingRule> PRIORITY_ORDER = Comparator
            .comparing((ResourcePricingRule rule) -> rule.getPriority() == null ? 0 : rule.getPriority());

    /** Meilleure regle : priorite, puis precision, puis la plus recente. */
    private static final Comparator<ResourcePricingRule> BEST = PRIORITY_ORDER
            .thenComparing(ResourcePriceEngine::specificity)
            .thenComparing(rule -> rule.getCreatedAt() == null ? java.time.Instant.EPOCH : rule.getCreatedAt())
            .thenComparing(rule -> rule.getId() == null ? 0L : rule.getId());

    private Rate rate(List<ResourcePricingRule> rules, ResourceBookingUnit unit, LocalDateTime at, LocalDateTime start,
                      long minutes, int participants, PriceContext ctx) {
        List<ResourcePricingRule> applicable = rules.stream()
                .filter(rule -> unit == rule.getResourceBookingUnit())
                .filter(rule -> applies(rule, at, start, minutes, participants, ctx))
                .toList();
        Optional<ResourcePricingRule> base = applicable.stream().filter(ResourcePriceEngine::isBase).max(BEST);
        ResourcePricingRule baseRule;
        BigDecimal value;
        String label;
        if (base.isPresent()) {
            baseRule = base.get();
            value = BigDecimal.valueOf(baseRule.getPrice());
            label = baseRule.getLabel();
        } else {
            // Regle permanente par unite (04/12/2026) : le prix de reference de l'unite passe avant
            // la deduction d'une autre unite (avant : la journee ramenee a l'heure l'emportait).
            Derived derived = derivedFirst() ? derive(rules, unit, at, start, minutes, participants, ctx)
                    : reference(rules, unit, at, minutes, participants, ctx);
            if (derived == null) {
                derived = derivedFirst() ? reference(rules, unit, at, minutes, participants, ctx)
                        : derive(rules, unit, at, start, minutes, participants, ctx);
            }
            if (derived == null) {
                return null;
            }
            baseRule = derived.source();
            value = derived.value();
            label = derived.label();
        }
        List<PriceResult.Adjustment> applied = new ArrayList<>();
        List<ResourcePricingRule> adjustments = applicable.stream().filter(rule -> rule.getAdjustmentType() != null).toList();

        Optional<ResourcePricingRule> fixed = adjustments.stream()
                .filter(rule -> rule.getAdjustmentType() == ResourcePriceAdjustmentType.FIXED_PRICE).max(BEST);
        if (fixed.isPresent()) {
            value = BigDecimal.valueOf(fixed.get().getAdjustmentValue() == null ? 0 : fixed.get().getAdjustmentValue());
            applied.add(adjustment(fixed.get()));
        }
        List<ResourcePricingRule> deltas = adjustments.stream()
                .filter(rule -> rule.getAdjustmentType() != ResourcePriceAdjustmentType.FIXED_PRICE).toList();

        // Majorations : la plus prioritaire des non cumulables, et toutes les cumulables.
        List<ResourcePricingRule> surcharges = new ArrayList<>();
        deltas.stream().filter(rule -> signum(rule) > 0).filter(rule -> !Boolean.TRUE.equals(rule.getStackable()))
                .max(BEST).ifPresent(surcharges::add);
        deltas.stream().filter(rule -> signum(rule) > 0).filter(rule -> Boolean.TRUE.equals(rule.getStackable()))
                .forEach(surcharges::add);
        surcharges.sort(BEST.reversed());
        for (ResourcePricingRule surcharge : surcharges) {
            value = apply(surcharge, value);
            applied.add(adjustment(surcharge));
        }

        // Remises : parmi les non cumulables, la plus prioritaire puis la plus avantageuse ; toutes les cumulables.
        BigDecimal reference = value;
        Comparator<ResourcePricingRule> bestDiscount = PRIORITY_ORDER
                .thenComparing((ResourcePricingRule rule) -> reference.subtract(apply(rule, reference)))
                .thenComparing(BEST);
        List<ResourcePricingRule> discounts = new ArrayList<>();
        deltas.stream().filter(rule -> signum(rule) < 0).filter(rule -> !Boolean.TRUE.equals(rule.getStackable()))
                .max(bestDiscount).ifPresent(discounts::add);
        deltas.stream().filter(rule -> signum(rule) < 0).filter(rule -> Boolean.TRUE.equals(rule.getStackable()))
                .forEach(discounts::add);
        discounts.sort(BEST.reversed());
        for (ResourcePricingRule discount : discounts) {
            value = apply(discount, value);
            applied.add(adjustment(discount));
        }
        if (value.signum() < 0) {
            value = BigDecimal.ZERO;
        }
        return new Rate(baseRule, value.setScale(4, RoundingMode.HALF_UP), List.copyOf(applied), label);
    }

    private static int signum(ResourcePricingRule rule) {
        return rule.getAdjustmentValue() == null ? 0 : Integer.signum(rule.getAdjustmentValue());
    }

    private static BigDecimal apply(ResourcePricingRule delta, BigDecimal value) {
        BigDecimal amount = BigDecimal.valueOf(delta.getAdjustmentValue() == null ? 0 : delta.getAdjustmentValue());
        return switch (delta.getAdjustmentType()) {
            case AMOUNT_DELTA -> value.add(amount);
            case PERCENT_DELTA -> value.add(value.multiply(amount).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
            case FIXED_PRICE -> value;
        };
    }

    /** Duree d'une unite en minutes pour les deductions au prorata ; nul pour la semaine et le mois. */
    private Long unitMinutes(ResourceBookingUnit unit) {
        return switch (unit) {
            case HOUR -> 60L;
            case HALF_DAY -> halfDayMinutes();
            case DAY -> dayMinutes();
            case WEEK, MONTH -> null;
        };
    }

    /** Unites dont un prix peut etre deduit, de la plus proche a la plus lointaine. */
    private static List<ResourceBookingUnit> sources(ResourceBookingUnit unit) {
        return switch (unit) {
            case HOUR -> List.of(ResourceBookingUnit.HALF_DAY, ResourceBookingUnit.DAY);
            case HALF_DAY -> List.of(ResourceBookingUnit.DAY, ResourceBookingUnit.HOUR);
            case DAY -> List.of(ResourceBookingUnit.HALF_DAY, ResourceBookingUnit.HOUR);
            case WEEK, MONTH -> List.of();
        };
    }

    /**
     * Prix de base deduit quand aucune regle de base de l'unite ne couvre l'instant : le prix de base
     * d'une unite voisine qui le couvre (sans ses ajustements), ramene au prorata de la duree.
     */
    private Derived derive(List<ResourcePricingRule> rules, ResourceBookingUnit unit, LocalDateTime at, LocalDateTime start,
                           long minutes, int participants, PriceContext ctx) {
        Long target = unitMinutes(unit);
        if (target == null) {
            return null;
        }
        for (ResourceBookingUnit source : sources(unit)) {
            Optional<ResourcePricingRule> base = rules.stream()
                    .filter(rule -> source == rule.getResourceBookingUnit())
                    .filter(ResourcePriceEngine::isBase)
                    .filter(rule -> applies(rule, at, start, minutes, participants, ctx))
                    .max(BEST);
            if (base.isPresent()) {
                long sourceMinutes = unitMinutes(source);
                BigDecimal value = BigDecimal.valueOf(base.get().getPrice()).multiply(BigDecimal.valueOf(target))
                        .divide(BigDecimal.valueOf(sourceMinutes), 4, RoundingMode.HALF_UP);
                String name = StringUtils.hasText(base.get().getLabel())
                        ? "« " + base.get().getLabel() + " »" : "n° " + base.get().getShortId();
                return new Derived(base.get(), value, "Déduit du prix " + unitLabel(source) + " " + name + " ("
                        + base.get().getPrice() + " XAF pour " + duration(sourceMinutes) + ", ramené " + per(unit) + ")");
            }
        }
        return null;
    }

    /**
     * Dernier repli : le prix de reference de l'unite, soit sa regle de base la plus generale qui vise
     * ce client (segment, plan, clients designes, canal, participants, validite) et cette duree de
     * reservation (04/12/2026 : une journee reservee a 8 h et plus ne sert plus a 7 h), hors de ses
     * jours, heures, jours feries et delai. Sans lui, un creneau non couvert sortait gratuit.
     */
    private Derived reference(List<ResourcePricingRule> rules, ResourceBookingUnit unit, LocalDateTime at, long minutes,
                              int participants, PriceContext ctx) {
        return rules.stream()
                .filter(rule -> unit == rule.getResourceBookingUnit())
                .filter(ResourcePriceEngine::isBase)
                .filter(rule -> appliesToClient(rule, at.toLocalDate(), participants, ctx))
                .filter(rule -> (rule.getMinDurationMinutes() == null || minutes >= rule.getMinDurationMinutes())
                        && (rule.getMaxDurationMinutes() == null || minutes <= rule.getMaxDurationMinutes()))
                .min(Comparator.comparing(ResourcePriceEngine::specificity)
                        .thenComparing(PRIORITY_ORDER.reversed())
                        .thenComparing(Comparator.comparing((ResourcePricingRule rule) ->
                                rule.getCreatedAt() == null ? java.time.Instant.EPOCH : rule.getCreatedAt()).reversed()))
                .map(rule -> new Derived(rule, BigDecimal.valueOf(rule.getPrice()), "Prix de référence "
                        + (StringUtils.hasText(rule.getLabel()) ? "« " + rule.getLabel() + " »" : "n° " + rule.getShortId())
                        + " appliqué hors de ses jours ou heures : aucun prix ne couvre ce créneau"))
                .orElse(null);
    }

    /** Conditions qui designent le client (et la validite), sans les conditions de calendrier. */
    private static boolean appliesToClient(ResourcePricingRule rule, LocalDate date, int participants, PriceContext ctx) {
        if (!validOn(rule, date)) {
            return false;
        }
        if (StringUtils.hasText(rule.getAudience())) {
            java.util.Set<String> keys = ctx.audienceKeys();
            if (com.sni.bokaticowork.features.ressource.dto.request.AudienceRef.split(rule.getAudience()).stream()
                    .noneMatch(ref -> keys.contains(ref.type() + ":" + ref.code()))) {
                return false;
            }
        }
        if (StringUtils.hasText(rule.getCustomerSegment())
                && (ctx.segments() == null || ctx.segments().stream().noneMatch(s -> s.equalsIgnoreCase(rule.getCustomerSegment())))) {
            return false;
        }
        if (StringUtils.hasText(rule.getPlanCode()) && !rule.getPlanCode().equalsIgnoreCase(ctx.planCode())) {
            return false;
        }
        if (rule.getMinParticipants() != null && participants < rule.getMinParticipants()) return false;
        if (rule.getMaxParticipants() != null && participants > rule.getMaxParticipants()) return false;
        return !StringUtils.hasText(rule.getChannel()) || rule.getChannel().equalsIgnoreCase(ctx.channel());
    }

    private static String unitLabel(ResourceBookingUnit unit) {
        return switch (unit) {
            case HOUR -> "horaire";
            case HALF_DAY -> "à la demi-journée";
            case DAY -> "à la journée";
            case WEEK -> "à la semaine";
            case MONTH -> "au mois";
        };
    }

    private static String per(ResourceBookingUnit unit) {
        return switch (unit) {
            case HOUR -> "à l'heure";
            case HALF_DAY -> "à la demi-journée";
            case DAY -> "à la journée";
            case WEEK -> "à la semaine";
            case MONTH -> "au mois";
        };
    }

    private static String duration(long minutes) {
        return minutes % 60 == 0 ? (minutes / 60) + " h" : minutes + " min";
    }

    private static PriceResult.Adjustment adjustment(ResourcePricingRule rule) {
        return new PriceResult.Adjustment(rule.getShortId(), rule.getLabel(), rule.getAdjustmentType().name(), rule.getAdjustmentValue());
    }

    static boolean isBase(ResourcePricingRule rule) {
        return rule.getAdjustmentType() == null && rule.getPrice() != null;
    }

    /** La regle s'applique-t-elle a cet instant de la reservation ? */
    boolean applies(ResourcePricingRule rule, LocalDateTime at, LocalDateTime start, long minutes, int participants, PriceContext ctx) {
        if (!validOn(rule, at.toLocalDate())) {
            return false;
        }
        List<Integer> days = days(rule);
        if (!days.isEmpty() && !days.contains(at.getDayOfWeek().getValue())) {
            return false;
        }
        if (!inWindow(rule.getStartsAt(), rule.getEndsAt(), at.toLocalTime())) {
            return false;
        }
        // Lot B10 : regle reservee a des clients (prix au cas par cas, membres, segments, plans).
        if (StringUtils.hasText(rule.getAudience())) {
            java.util.Set<String> keys = ctx.audienceKeys();
            if (com.sni.bokaticowork.features.ressource.dto.request.AudienceRef.split(rule.getAudience()).stream().noneMatch(ref -> keys.contains(ref.type() + ":" + ref.code()))) {
                return false;
            }
        }
        // Lot R5a : jours feries (nationaux calcules et ajoutes par l'equipe).
        if (StringUtils.hasText(rule.getHolidayMode())) {
            boolean holiday = holidays.test(at.toLocalDate());
            if ("ONLY".equalsIgnoreCase(rule.getHolidayMode()) != holiday) {
                return false;
            }
        }
        if (StringUtils.hasText(rule.getCustomerSegment())
                && (ctx.segments() == null || ctx.segments().stream().noneMatch(s -> s.equalsIgnoreCase(rule.getCustomerSegment())))) {
            return false;
        }
        if (StringUtils.hasText(rule.getPlanCode()) && !rule.getPlanCode().equalsIgnoreCase(ctx.planCode())) {
            return false;
        }
        if (rule.getMinParticipants() != null && participants < rule.getMinParticipants()) return false;
        if (rule.getMaxParticipants() != null && participants > rule.getMaxParticipants()) return false;
        if (rule.getMinDurationMinutes() != null && minutes < rule.getMinDurationMinutes()) return false;
        if (rule.getMaxDurationMinutes() != null && minutes > rule.getMaxDurationMinutes()) return false;
        long lead = ctx.now() == null ? Long.MAX_VALUE : Duration.between(ctx.now(), start).toMinutes();
        if (rule.getLastMinuteMinutes() != null && lead > rule.getLastMinuteMinutes()) return false;
        if (rule.getMinLeadMinutes() != null && lead < rule.getMinLeadMinutes()) return false;
        return !StringUtils.hasText(rule.getChannel()) || rule.getChannel().equalsIgnoreCase(ctx.channel());
    }

    private static boolean validOn(ResourcePricingRule rule, LocalDate date) {
        return (rule.getValidFrom() == null || !date.isBefore(rule.getValidFrom()))
                && (rule.getValidUntil() == null || !date.isAfter(rule.getValidUntil()));
    }

    /** Plage horaire [debut, fin[ ; une plage qui passe minuit (22:00-06:00) est admise. */
    static boolean inWindow(LocalTime from, LocalTime to, LocalTime time) {
        if (from == null && to == null) return true;
        LocalTime start = from == null ? LocalTime.MIN : from;
        if (to == null) return !time.isBefore(start);
        if (start.isBefore(to)) return !time.isBefore(start) && time.isBefore(to);
        return !time.isBefore(start) || time.isBefore(to);
    }

    static List<Integer> days(ResourcePricingRule rule) {
        if (StringUtils.hasText(rule.getDaysOfWeek())) {
            return Arrays.stream(rule.getDaysOfWeek().split("[,; ]+")).filter(StringUtils::hasText)
                    .map(String::trim).map(Integer::valueOf).toList();
        }
        return rule.getDayOfWeek() == null ? List.of() : List.of(rule.getDayOfWeek());
    }

    /** Nombre de conditions posees : la regle la plus precise l'emporte a priorite egale. */
    static int specificity(ResourcePricingRule rule) {
        int count = 0;
        if (!days(rule).isEmpty()) count++;
        if (rule.getStartsAt() != null || rule.getEndsAt() != null) count++;
        if (rule.getValidFrom() != null || rule.getValidUntil() != null) count++;
        if (StringUtils.hasText(rule.getCustomerSegment())) count++;
        if (StringUtils.hasText(rule.getPlanCode())) count += 2;
        if (rule.getMinParticipants() != null || rule.getMaxParticipants() != null) count++;
        if (rule.getMinDurationMinutes() != null || rule.getMaxDurationMinutes() != null) count++;
        if (rule.getLastMinuteMinutes() != null || rule.getMinLeadMinutes() != null) count++;
        if (StringUtils.hasText(rule.getChannel())) count++;
        // Lot B10 : un prix designe pour des clients l'emporte sur les conditions generales.
        if (StringUtils.hasText(rule.getAudience())) count += 3;
        return count;
    }

    /** Bornes des tranches : debut, fin, minuits, et bornes horaires des regles a l'heure, a la demi-journee et a la journee. */
    private static List<LocalDateTime> bounds(List<ResourcePricingRule> rules, LocalDateTime start, LocalDateTime end) {
        TreeSet<LocalDateTime> points = new TreeSet<>();
        points.add(start);
        points.add(end);
        List<LocalTime> times = new ArrayList<>();
        times.add(LocalTime.MIDNIGHT);
        for (ResourcePricingRule rule : rules) {
            if (!DAY_UNITS.contains(rule.getResourceBookingUnit())) continue;
            if (rule.getStartsAt() != null) times.add(rule.getStartsAt());
            if (rule.getEndsAt() != null) times.add(rule.getEndsAt());
        }
        for (LocalDate day = start.toLocalDate(); !day.isAfter(end.toLocalDate()); day = day.plusDays(1)) {
            for (LocalTime time : times) {
                LocalDateTime point = day.atTime(time);
                if (point.isAfter(start) && point.isBefore(end)) {
                    points.add(point);
                }
            }
        }
        return new ArrayList<>(points);
    }

    // ------------------------------------------------------------ combinaison (04/12/2026)

    /** Unites d'une journee, combinables entre elles. */
    private static final java.util.Set<ResourceBookingUnit> DAY_UNITS = java.util.Collections.unmodifiableSet(
            java.util.EnumSet.of(ResourceBookingUnit.HOUR, ResourceBookingUnit.HALF_DAY, ResourceBookingUnit.DAY));

    /** Morceau facture : des heures, ou un forfait decoupe ; ses lignes et sa fin. */
    private record Segment(ResourceBookingUnit unit, LocalDateTime to, BigDecimal amount, int multiplier, List<PriceResult.Line> lines) {
    }

    /** Suite de morceaux d'un jour, et son cout. */
    private record Path(BigDecimal amount, List<Segment> segments) {
    }

    /**
     * Suite la moins chere d'heures et de forfaits parmi {@code allowed}, jour par jour (coupe a
     * minuit). Un forfait couvre sa duree (demi-journee 5 h, journee 10 h) ou le reste du jour ; sur
     * plusieurs jours, une journee couvre le jour entier et une demi-journee sa moitie, comme avant.
     */
    private Candidate combine(Resource resource, List<ResourcePricingRule> rules, java.util.Set<ResourceBookingUnit> allowed,
                              LocalDateTime start, LocalDateTime end, int participants, long minutes, PriceContext ctx) {
        List<ResourceBookingUnit> units = ORDER.stream().filter(allowed::contains)
                .filter(unit -> rules.stream().anyMatch(rule -> unit == rule.getResourceBookingUnit()))
                .toList();
        if (units.isEmpty()) {
            return null;
        }
        List<LocalDateTime> points = bounds(rules, start, end);
        boolean multiDay = !start.toLocalDate().equals(end.minusNanos(1).toLocalDate());
        List<Segment> segments = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        LocalDateTime pieceStart = start;
        while (pieceStart.isBefore(end)) {
            LocalDateTime midnight = pieceStart.toLocalDate().plusDays(1).atStartOfDay();
            LocalDateTime pieceEnd = midnight.isBefore(end) ? midnight : end;
            Path path = best(resource, rules, units, points, pieceStart, pieceStart, pieceEnd, multiDay, start, minutes, participants, ctx,
                    new java.util.HashMap<>());
            if (path == null) {
                return null;
            }
            segments.addAll(path.segments());
            total = total.add(path.amount());
            pieceStart = pieceEnd;
        }
        java.util.Set<ResourceBookingUnit> used = java.util.EnumSet.noneOf(ResourceBookingUnit.class);
        segments.forEach(segment -> used.add(segment.unit()));
        int multiplier = segments.stream().mapToInt(Segment::multiplier).max().orElse(1);
        List<PriceResult.Line> lines = new ArrayList<>();
        for (Segment segment : segments) {
            for (PriceResult.Line line : segment.lines()) {
                PriceResult.Line previous = lines.isEmpty() ? null : lines.get(lines.size() - 1);
                if (previous != null && line.unit() == ResourceBookingUnit.HOUR && previous.unit() == ResourceBookingUnit.HOUR
                        && previous.to().equals(line.from()) && Objects.equals(previous.baseRuleId(), line.baseRuleId())
                        && Objects.equals(previous.baseRuleLabel(), line.baseRuleLabel())
                        && previous.unitPrice().compareTo(line.unitPrice()) == 0 && previous.adjustments().equals(line.adjustments())) {
                    lines.set(lines.size() - 1, new PriceResult.Line(previous.from(), line.to(), previous.units().add(line.units()),
                            previous.unitPrice(), previous.baseRuleId(), previous.baseRuleLabel(), previous.adjustments(),
                            previous.amount().add(line.amount()), ResourceBookingUnit.HOUR));
                } else {
                    lines.add(line);
                }
            }
        }
        BigDecimal hours = BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
        boolean mixed = used.size() > 1;
        ResourceBookingUnit unit = mixed ? ResourceBookingUnit.HOUR : used.iterator().next();
        BigDecimal count = unit == ResourceBookingUnit.HOUR ? hours
                : BigDecimal.valueOf(segments.size()).setScale(4, RoundingMode.HALF_UP);
        return new Candidate(unit, count, multiplier, total.setScale(4, RoundingMode.HALF_UP), List.copyOf(lines), mixed);
    }

    /** Meilleure suite de morceaux de {@code from} a la fin du jour (memoisee par instant). */
    private Path best(Resource resource, List<ResourcePricingRule> rules, List<ResourceBookingUnit> units, List<LocalDateTime> points,
                      LocalDateTime pieceStart, LocalDateTime from, LocalDateTime pieceEnd, boolean multiDay, LocalDateTime start,
                      long minutes, int participants, PriceContext ctx, Map<LocalDateTime, Optional<Path>> memo) {
        if (!from.isBefore(pieceEnd)) {
            return new Path(BigDecimal.ZERO, List.of());
        }
        Optional<Path> known = memo.get(from);
        if (known != null) {
            return known.orElse(null);
        }
        Path bestPath = null;
        for (ResourceBookingUnit unit : units) {
            Segment segment;
            if (unit == ResourceBookingUnit.HOUR) {
                // Tranche d'heures jusqu'a la prochaine borne, au plus un pas : un forfait peut ainsi
                // commencer a chaque pas (une heure par defaut), pas seulement aux bornes des regles.
                LocalDateTime to = points.stream().filter(point -> point.isAfter(from)).findFirst().orElse(pieceEnd);
                LocalDateTime step = from.plusMinutes(forfaitStartStep());
                if (units.size() > 1 && step.isBefore(to)) {
                    to = step;
                }
                segment = hours(resource, rules, from, to.isAfter(pieceEnd) ? pieceEnd : to, start, minutes, participants, ctx);
            } else {
                long length = multiDay
                        ? (unit == ResourceBookingUnit.DAY ? Duration.between(pieceStart, pieceEnd).toMinutes()
                        : ceil(Duration.between(pieceStart, pieceEnd).toMinutes(), 2))
                        : (unit == ResourceBookingUnit.DAY ? dayMinutes() : halfDayMinutes());
                LocalDateTime to = from.plusMinutes(Math.max(1, length));
                segment = forfait(resource, rules, points, unit, from, to.isAfter(pieceEnd) ? pieceEnd : to, start, minutes,
                        participants, ctx);
            }
            if (segment == null) {
                continue;
            }
            Path rest = best(resource, rules, units, points, pieceStart, segment.to(), pieceEnd, multiDay, start, minutes, participants,
                    ctx, memo);
            if (rest == null) {
                continue;
            }
            List<Segment> segments = new ArrayList<>();
            segments.add(segment);
            segments.addAll(rest.segments());
            Path candidate = new Path(segment.amount().add(rest.amount()), segments);
            if (bestPath == null || candidate.amount().compareTo(bestPath.amount()) < 0
                    || (candidate.amount().compareTo(bestPath.amount()) == 0 && candidate.segments().size() < bestPath.segments().size())) {
                bestPath = candidate;
            }
        }
        memo.put(from, Optional.ofNullable(bestPath));
        return bestPath;
    }

    /** Heures de {@code from} a {@code to} (une tranche : meme regle de bout en bout). */
    private Segment hours(Resource resource, List<ResourcePricingRule> rules, LocalDateTime from, LocalDateTime to, LocalDateTime start,
                          long minutes, int participants, PriceContext ctx) {
        Rate rate = rate(rules, ResourceBookingUnit.HOUR, from, start, minutes, participants, ctx);
        if (rate == null) {
            return null;
        }
        int multiplier = multiplier(resource, rate.base, participants);
        BigDecimal hours = BigDecimal.valueOf(Duration.between(from, to).toMinutes()).divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
        BigDecimal amount = rate.value.multiply(hours).multiply(BigDecimal.valueOf(multiplier)).setScale(4, RoundingMode.HALF_UP);
        return new Segment(ResourceBookingUnit.HOUR, to, amount, multiplier, List.of(new PriceResult.Line(from.toString(), to.toString(),
                hours, rate.value, rate.base.getShortId(), rate.label, rate.adjustments, amount, ResourceBookingUnit.HOUR)));
    }

    /**
     * Un forfait de {@code from} a {@code to}, decoupe aux bornes des regles : chaque tranche paie sa
     * part du forfait (sa duree sur celle du forfait) au prix et aux ajustements de son creneau.
     */
    private Segment forfait(Resource resource, List<ResourcePricingRule> rules, List<LocalDateTime> points, ResourceBookingUnit unit,
                            LocalDateTime from, LocalDateTime to, LocalDateTime start, long minutes, int participants, PriceContext ctx) {
        List<LocalDateTime> cuts = new ArrayList<>();
        cuts.add(from);
        if (sliceForfaits()) {
            points.stream().filter(point -> point.isAfter(from) && point.isBefore(to)).forEach(cuts::add);
        }
        cuts.add(to);
        BigDecimal length = BigDecimal.valueOf(Duration.between(from, to).toMinutes());
        List<PriceResult.Line> lines = new ArrayList<>();
        BigDecimal amount = BigDecimal.ZERO;
        int multiplier = 1;
        for (int i = 0; i + 1 < cuts.size(); i++) {
            LocalDateTime a = cuts.get(i);
            LocalDateTime b = cuts.get(i + 1);
            Rate rate = rate(rules, unit, a, start, minutes, participants, ctx);
            if (rate == null) {
                return null;
            }
            multiplier = multiplier(resource, rate.base, participants);
            BigDecimal share = BigDecimal.valueOf(Duration.between(a, b).toMinutes()).divide(length, 4, RoundingMode.HALF_UP);
            BigDecimal lineAmount = rate.value.multiply(BigDecimal.valueOf(Duration.between(a, b).toMinutes()))
                    .multiply(BigDecimal.valueOf(multiplier)).divide(length, 4, RoundingMode.HALF_UP);
            PriceResult.Line previous = lines.isEmpty() ? null : lines.get(lines.size() - 1);
            if (previous != null && Objects.equals(previous.baseRuleId(), rate.base.getShortId())
                    && Objects.equals(previous.baseRuleLabel(), rate.label)
                    && previous.unitPrice().compareTo(rate.value) == 0 && previous.adjustments().equals(rate.adjustments)) {
                lines.set(lines.size() - 1, new PriceResult.Line(previous.from(), b.toString(), previous.units().add(share),
                        previous.unitPrice(), previous.baseRuleId(), previous.baseRuleLabel(), previous.adjustments(),
                        previous.amount().add(lineAmount), unit));
            } else {
                lines.add(new PriceResult.Line(a.toString(), b.toString(), share, rate.value, rate.base.getShortId(), rate.label,
                        rate.adjustments, lineAmount, unit));
            }
            amount = amount.add(lineAmount);
        }
        if (lines.size() == 1) {
            PriceResult.Line only = lines.get(0);
            lines.set(0, new PriceResult.Line(only.from(), only.to(), BigDecimal.ONE.setScale(4), only.unitPrice(), only.baseRuleId(),
                    only.baseRuleLabel(), only.adjustments(), only.amount(), unit));
        }
        return new Segment(unit, to, amount, multiplier, List.copyOf(lines));
    }

    private static long ceil(long value, long divisor) {
        return (long) Math.ceil((double) value / divisor);
    }
}
