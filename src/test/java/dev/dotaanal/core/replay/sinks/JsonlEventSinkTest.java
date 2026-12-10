package dev.dotaanal.core.replay.sinks;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.dotaanal.event.EventFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import static org.assertj.core.api.Assertions.assertThat;

/** Blueprint §20.2: incomplete runs preserve partial data and never replace success. */
class JsonlEventSinkTest {

    @Test
    void successfulCommitPublishesCanonicalFileAndSidecars(@TempDir Path tempDir) throws Exception {
        Path canonical = tempDir.resolve("events").resolve("match.events.jsonl");
        JsonlEventSink sink = new JsonlEventSink(canonical, EventFixtures.MATCH_ID);
        sink.accept(EventFixtures.death(1, 60L, 60.0));
        sink.accept(EventFixtures.purchase(2, 61L, 61.0));
        sink.flush();

        String content = Files.readString(sink.pendingPath());
        assertThat(sink.count()).isEqualTo(2);
        assertThat(sink.sha256()).isEqualTo(sha256(content));

        sink.commit(true);

        assertThat(canonical).exists();
        assertThat(Files.readString(canonical)).isEqualTo(content);
        assertThat(sink.pendingPath()).doesNotExist();
        assertThat(sink.sha256()).isEqualTo(sha256(content));

        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode meta = mapper.readTree(canonical.resolveSibling("match.events.jsonl.meta.json").toFile());
        assertThat(meta.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(meta.get("event_count").asInt()).isEqualTo(2);
        assertThat(meta.get("sha256").asText()).isEqualTo(sha256(content));
        assertThat(Files.readString(canonical.resolveSibling("match.events.jsonl.sha256")))
                .startsWith(sha256(content) + "  ");
    }

    @Test
    void incompleteCommitKeepsPreviousSuccessUntouchedAndPreservesPartial(@TempDir Path tempDir)
            throws Exception {
        Path canonical = tempDir.resolve("events").resolve("match.events.jsonl");
        Files.createDirectories(canonical.getParent());
        Files.writeString(canonical, "previous success\n");
        Path previousMeta = canonical.resolveSibling("match.events.jsonl.meta.json");
        Files.writeString(previousMeta, "previous meta\n");

        JsonlEventSink sink = new JsonlEventSink(canonical, EventFixtures.MATCH_ID);
        sink.accept(EventFixtures.death(1, 60L, 60.0));
        sink.flush();
        sink.commit(false);

        assertThat(Files.readString(canonical)).isEqualTo("previous success\n");
        assertThat(Files.readString(previousMeta)).isEqualTo("previous meta\n");
        assertThat(sink.pendingPath()).exists();
        assertThat(Files.readString(sink.pendingPath()))
                .isEqualTo(Files.readAllLines(sink.pendingPath()).get(0) + "\n");
        assertThat(canonical.resolveSibling("match.events.jsonl.sha256")).doesNotExist();
    }

    private static String sha256(String value) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(String.format("%02x", b & 0xff));
        }
        return out.toString();
    }
}
