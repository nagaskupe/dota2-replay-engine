package dev.dotaanal.model;

import dev.dotaanal.event.EventFixtures;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.match.Match;
import dev.dotaanal.model.match.Player;
import dev.dotaanal.model.match.Team;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModelTypesTest {

    @Test
    void convertsRawDotaPlayerSlotsToNormalizedRange() {
        HeroSlot dire = HeroSlot.fromDotaPlayerSlot(130, Team.DIRE, "npc_dota_hero_phoenix");
        assertThat(dire.slot()).isEqualTo(7);
        assertThat(dire.dotaPlayerSlot()).isEqualTo(130);

        HeroSlot radiant = HeroSlot.fromDotaPlayerSlot(2, Team.RADIANT, "npc_dota_hero_wraith_king");
        assertThat(radiant.slot()).isEqualTo(2);
        assertThat(radiant.dotaPlayerSlot()).isEqualTo(2);
    }

    @Test
    void rejectsInvalidSlotsAndTeamMismatch() {
        assertThatThrownBy(() -> HeroSlot.fromDotaPlayerSlot(7, Team.DIRE, "hero"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HeroSlot(7, Team.RADIANT, "hero"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void matchUsesReplayTimeAndRejectsDuplicateSlots() {
        HeroSlot slot = new HeroSlot(0, Team.RADIANT, "hero_a");
        Player player = new Player(123L, slot, "carry");
        Match match = new Match(1L, "7.39", ReplayTime.ofSeconds(1800.0), "All Pick", "radiant", List.of(player));
        assertThat(match.duration().seconds()).isEqualTo(1800.0);
        assertThat(player.slot()).isEqualTo(0);

        assertThatThrownBy(() -> new Match(1L, "7.39", ReplayTime.ofSeconds(10.0), "All Pick", "radiant",
                List.of(player, new Player(456L, slot, "support"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deathWithoutKillerRemainsUnknown() {
        DeathEvent death = new DeathEvent(EventFixtures.id(42), EventFixtures.MATCH_ID,
                Tick.of(10L), ReplayTime.ofSeconds(10.0), EventSource.COMBAT_LOG,
                EventFixtures.VICTIM, Optional.empty(), new Vec2(0.0, 0.0));
        assertThat(death.killer()).isEmpty();
    }
}
