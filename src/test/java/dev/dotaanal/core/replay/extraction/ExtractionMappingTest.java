package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.match.Team;
import dev.dotaanal.model.spatial.Vec2;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Phase 3 mappings confirmed on F001 (`reports/phase3_probe_9095699806.txt`). */
class ExtractionMappingTest {

    @Test
    void teamNumbersAndSource2IdsUseConfirmedMapping() {
        assertThat(Team.fromDotaTeamNumber(2)).isEqualTo(Team.RADIANT);
        assertThat(Team.fromDotaTeamNumber(3)).isEqualTo(Team.DIRE);
        assertThatThrownBy(() -> Team.fromDotaTeamNumber(4))
                .isInstanceOf(IllegalArgumentException.class);

        Map<Integer, Integer> expected = new LinkedHashMap<>();
        expected.put(0, 0);
        expected.put(2, 1);
        expected.put(4, 2);
        expected.put(6, 3);
        expected.put(8, 4);
        expected.put(10, 5);
        expected.put(12, 6);
        expected.put(14, 7);
        expected.put(16, 8);
        expected.put(18, 9);

        expected.forEach((sourceId, slot) -> {
            Team team = slot <= 4 ? Team.RADIANT : Team.DIRE;
            HeroSlot mapped = HeroSlot.fromSource2PlayerId(sourceId, team, "npc_dota_hero_test");
            assertThat(mapped.slot()).as("Source 2 id %d", sourceId).isEqualTo(slot);
            assertThat(mapped.team()).isEqualTo(team);
        });

        assertThatThrownBy(() -> HeroSlot.fromSource2PlayerId(1, Team.RADIANT, "spectator"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HeroSlot.fromSource2PlayerId(10, Team.RADIANT, "wrong team"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HeroSlot.fromSource2PlayerId(8, Team.DIRE, "wrong team"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void playerRegistryFinalizesSlotsWhenControllerAndHeroArriveInEitherOrder() {
        ParserDiagnostics first = new ParserDiagnostics();
        PlayerRegistry controllerFirst = new PlayerRegistry(first);
        controllerFirst.registerController(12, 3, 76561197960265730L, "PlayerOne");
        assertThat(controllerFirst.byPlayerId(12)).isEmpty();
        controllerFirst.registerHero(12, 3, "npc_dota_hero_centaur");

        HeroSlot dire = controllerFirst.byPlayerId(12).orElseThrow();
        assertThat(dire.slot()).isEqualTo(6);
        assertThat(dire.team()).isEqualTo(Team.DIRE);
        assertThat(dire.heroName()).isEqualTo("npc_dota_hero_centaur");
        assertThat(controllerFirst.byName("NPC_DOTA_HERO_CENTAUR")).contains(dire);
        assertThat(controllerFirst.byName("playerone")).contains(dire);
        assertThat(controllerFirst.players()).hasSize(1);
        assertThat(controllerFirst.players().get(0).accountId()).isEqualTo(76561197960265730L);

        PlayerRegistry heroFirst = new PlayerRegistry(new ParserDiagnostics());
        heroFirst.registerHero(0, 2, "npc_dota_hero_phoenix");
        HeroSlot radiant = heroFirst.byPlayerId(0).orElseThrow();
        assertThat(radiant.slot()).isEqualTo(0);
        assertThat(radiant.team()).isEqualTo(Team.RADIANT);

        heroFirst.registerController(0, 2, 76561197960265731L, "PlayerTwo");
        assertThat(heroFirst.byPlayerId(0)).contains(radiant);
        assertThat(heroFirst.byName("playertwo")).contains(radiant);
    }

    @Test
    void source2CoordinatesUseConfirmedCellFormulaAndRejectMissingState() {
        Vec2 position = Source2Coordinates.fromBody(128, 127, 12.5f, -3.25f).orElseThrow();
        assertThat(position.x()).isEqualTo(12.5);
        assertThat(position.y()).isEqualTo(-131.25);

        assertThat(Source2Coordinates.fromBody(Integer.MIN_VALUE, 128, 0.0f, 0.0f)).isEmpty();
        assertThat(Source2Coordinates.fromBody(128, 128, Float.NaN, 0.0f)).isEmpty();
        assertThat(Source2Coordinates.fromBody(1000, 128, 0.0f, 0.0f)).isEmpty();
    }
}
