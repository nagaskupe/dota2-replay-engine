package dev.dotaanal.core.replay.sinks;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.serialization.event.EventJsonCodec;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Objects;

/** JSONL sink with a same-directory pending file and deterministic sidecars. */
public final class JsonlEventSink implements EventSink {

    private final Path canonicalPath;
    private final Path pendingPath;
    private final long matchId;
    private final EventJsonCodec codec = new EventJsonCodec();
    private final MessageDigest digest = newDigest();

    private BufferedWriter writer;
    private int count;
    private boolean closed;

    public JsonlEventSink(Path canonicalPath, long matchId) throws ReplayReadException {
        this.canonicalPath = Objects.requireNonNull(canonicalPath, "canonicalPath").toAbsolutePath().normalize();
        this.matchId = matchId;
        String fileName = this.canonicalPath.getFileName().toString();
        this.pendingPath = this.canonicalPath.resolveSibling(fileName + ".partial");
        try {
            Path parent = this.canonicalPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.deleteIfExists(pendingPath);
            writer = Files.newBufferedWriter(pendingPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ReplayReadException("cannot initialize JSONL sink " + pendingPath + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void accept(GameEvent event) {
        if (closed || writer == null) {
            throw new IllegalStateException("event sink is already closed");
        }
        Objects.requireNonNull(event, "event");
        String line = codec.toJson(event);
        try {
            writer.write(line);
            writer.write('\n');
            digest.update(line.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write event to " + pendingPath, e);
        }
        count++;
    }

    @Override
    public Path pendingPath() {
        return pendingPath;
    }

    @Override
    public int count() {
        return count;
    }

    @Override
    public String sha256() {
        byte[] value = copyDigest().digest();
        StringBuilder out = new StringBuilder(value.length * 2);
        for (byte b : value) {
            out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return out.toString();
    }

    @Override
    public void flush() {
        closeWriter();
    }

    @Override
    public void commit(boolean complete) throws ReplayReadException {
        String hash = sha256();
        closeWriter();
        if (!complete) {
            return;
        }
        try {
            Files.move(pendingPath, canonicalPath, StandardCopyOption.REPLACE_EXISTING);
            writeSidecars(hash);
        } catch (IOException e) {
            throw new ReplayReadException("cannot commit event file " + canonicalPath + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void abort() {
        closeWriter();
    }

    private void closeWriter() {
        if (closed) {
            return;
        }
        closed = true;
        if (writer == null) {
            return;
        }
        try {
            writer.close();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot close event sink " + pendingPath, e);
        }
    }

    private void writeSidecars(String hash) throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();
        ObjectNode meta = mapper.createObjectNode();
        meta.put("schema_version", EventSchema.SCHEMA_VERSION);
        meta.put("parser_version", EventSchema.PARSER_VERSION);
        meta.put("match_id", matchId);
        meta.put("event_count", count);
        meta.put("sha256", hash);
        meta.put("status", "SUCCESS");
        Files.writeString(canonicalPath.resolveSibling(canonicalPath.getFileName() + ".meta.json"),
                mapper.writeValueAsString(meta) + "\n", StandardCharsets.UTF_8);
        Files.writeString(canonicalPath.resolveSibling(canonicalPath.getFileName() + ".sha256"),
                hash + "  " + canonicalPath.getFileName() + "\n", StandardCharsets.UTF_8);
    }

    private MessageDigest copyDigest() {
        try {
            return (MessageDigest) digest.clone();
        } catch (CloneNotSupportedException e) {
            throw new IllegalStateException("SHA-256 digest state cannot be copied", e);
        }
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
