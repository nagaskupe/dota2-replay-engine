package dev.dotaanal.serialization.event;

import dev.dotaanal.event.EventFixtures;
import dev.dotaanal.model.event.EventIdFormat;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.EventType;
import dev.dotaanal.model.time.Tick;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventIdGeneratorTest {

    @Test
    void generatesValidDeterministicIds() {
        var event = EventFixtures.death(1, 60L, 60.0);
        String first = EventIdGenerator.generate(event, 0);
        String second = EventIdGenerator.generate(event, 0);

        assertThat(first).isEqualTo(second);
        assertThat(EventIdFormat.isValid(first)).isTrue();
    }

    @Test
    void sequenceAndPayloadAffectId() {
        var event = EventFixtures.purchase(2, 61L, 61.0);
        String first = EventIdGenerator.generate(event, 0);
        String second = EventIdGenerator.generate(event, 1);
        String third = EventIdGenerator.generate(
                event.matchId(), event.tick(), EventType.PURCHASE, EventSource.ITEM_STATE, 0,
                Map.of("item", "item_black_king_bar", "cost", 4051L));

        assertThat(second).isNotEqualTo(first);
        assertThat(third).isNotEqualTo(first);
    }

    @Test
    void unknownTickIsPartOfIdAndDistinctFromZero() {
        String unknown = EventIdGenerator.generate(
                EventFixtures.MATCH_ID, Tick.UNKNOWN, EventType.DEATH, EventSource.COMBAT_LOG, 0,
                Map.of("victim_slot", 2));
        String zero = EventIdGenerator.generate(
                EventFixtures.MATCH_ID, Tick.ZERO, EventType.DEATH, EventSource.COMBAT_LOG, 0,
                Map.of("victim_slot", 2));
        assertThat(unknown).isNotEqualTo(zero);
    }

    @Test
    void rejectsInvalidSequence() {
        assertThatThrownBy(() -> EventIdGenerator.generate(EventFixtures.death(1, 1L, 1.0), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
