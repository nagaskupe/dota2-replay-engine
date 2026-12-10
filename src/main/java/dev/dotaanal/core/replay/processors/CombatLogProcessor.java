package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.extraction.HeroStateRegistry;
import dev.dotaanal.model.event.AbilityEvent;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.Tick;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.CombatLogEntry;
import skadistats.clarity.processor.gameevents.OnCombatLogEntry;
import skadistats.clarity.processor.runner.Context;

import java.util.Optional;

/**
 * Normalizes only combat-log categories confirmed on a real DEM.
 *
 * <p>Numeric damage labels are preserved verbatim: their semantics remain
 * UNKNOWN, so this processor never invents physical/magical categories.
 */
public final class CombatLogProcessor implements ExtractionProcessor {

    @Insert
    private Context clarity;

    private final ExtractionContext extraction;

    public CombatLogProcessor(ExtractionContext extraction) {
        this.extraction = extraction;
    }

    @OnCombatLogEntry
    public void onCombatLogEntry(CombatLogEntry entry) {
        if (clarity == null || !entry.hasType()) {
            return;
        }
        int tickValue = clarity.getTick();
        extraction.updateRuntime(
                clarity.getEngineType() == null ? null : clarity.getEngineType().toString(),
                clarity.getBuildNumber(),
                clarity.getGameVersion(),
                clarity.getMillisPerTick(),
                tickValue > 0 ? Tick.of(tickValue) : null);
        if (tickValue < 0) {
            return;
        }
        Tick tick = Tick.of(tickValue);
        switch (entry.getType().name()) {
            case "DOTA_COMBATLOG_DEATH" -> death(tick, entry);
            case "DOTA_COMBATLOG_DAMAGE" -> damage(tick, entry);
            case "DOTA_COMBATLOG_PURCHASE" -> purchase(tick, entry);
            case "DOTA_COMBATLOG_ABILITY" -> ability(tick, entry);
            default -> extraction.diagnostics().increment("combat_log.unsupported_type");
        }
    }

    private void death(Tick tick, CombatLogEntry entry) {
        Optional<HeroSlot> victim = heroSlot(entry.hasTargetName() ? entry.getTargetName() : null);
        if (victim.isEmpty()) {
            extraction.diagnostics().increment("combat_log.death_without_hero_victim");
            return;
        }
        Optional<HeroStateRegistry.HeroObservation> state = extraction.heroes().latest(victim.get());
        if (state.isEmpty() || !state.get().tick().isKnown()) {
            extraction.diagnostics().increment("combat_log.death_without_known_position");
            return;
        }
        Vec2 position = state.get().position();
        Optional<HeroSlot> killer = heroSlot(entry.hasAttackerName() ? entry.getAttackerName() : null);
        extraction.events().death(tick, victim.get(), killer, position);
    }

    private void damage(Tick tick, CombatLogEntry entry) {
        Optional<HeroSlot> victim = heroSlot(entry.hasTargetName() ? entry.getTargetName() : null);
        if (victim.isEmpty()) {
            extraction.diagnostics().increment("combat_log.damage_without_hero_victim");
            return;
        }
        Optional<HeroSlot> attacker = heroSlot(entry.hasAttackerName() ? entry.getAttackerName() : null);
        String damageType = entry.hasDamageType()
                ? String.valueOf(entry.getDamageType()) : "UNKNOWN";
        String ability = text(entry.hasInflictorName() ? entry.getInflictorName() : null);
        if (ability == null) {
            ability = text(entry.hasDamageSourceName() ? entry.getDamageSourceName() : null);
        }
        long amount = entry.hasValue() ? Math.max(0L, entry.getValue()) : 0L;
        extraction.events().damage(tick, attacker, victim.get(), amount, damageType,
                Optional.ofNullable(ability));
    }

    private void purchase(Tick tick, CombatLogEntry entry) {
        Optional<HeroSlot> player = heroSlot(entry.hasTargetName() ? entry.getTargetName() : null);
        String item = text(entry.getValueName());
        if (player.isEmpty() || item == null) {
            extraction.diagnostics().increment("combat_log.purchase_without_hero_or_item");
            return;
        }
        long cost = entry.hasValue() ? Math.max(0L, entry.getValue()) : 0L;
        extraction.events().purchase(tick, player.get(), item, cost);
    }

    private void ability(Tick tick, CombatLogEntry entry) {
        Optional<HeroSlot> player = heroSlot(entry.hasAttackerName() ? entry.getAttackerName() : null);
        String ability = text(entry.hasInflictorName() ? entry.getInflictorName() : null);
        if (player.isEmpty() || ability == null) {
            extraction.diagnostics().increment("combat_log.ability_without_hero_or_ability");
            return;
        }
        extraction.events().ability(tick, player.get(), ability, AbilityEvent.Kind.CAST);
    }

    private Optional<HeroSlot> heroSlot(String name) {
        return extraction.players().byName(name);
    }

    private static String text(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().complete("CombatLogProcessor");
    }
}
