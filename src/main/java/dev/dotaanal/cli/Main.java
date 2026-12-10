package dev.dotaanal.cli;

import dev.dotaanal.core.replay.ReplayMetadataReader;
import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.core.replay.ReplayRunner;
import dev.dotaanal.core.replay.extraction.ReplayExtractionResult;

import java.nio.file.Files;
import java.nio.file.Path;

/** Command line entry point: one Dota 2 replay in, JSON artifacts out. */
public final class Main {

    private static final String USAGE =
            "usage: replay-engine <replay.dem> <out-dir> [position-sampling-seconds]";

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length < 2 || args.length > 3) {
            System.err.println(USAGE);
            return 1;
        }
        double interval = 1.0;
        if (args.length == 3) {
            try {
                interval = Double.parseDouble(args[2]);
            } catch (NumberFormatException e) {
                interval = Double.NaN;
            }
            if (!(interval > 0.0 && Double.isFinite(interval))) {
                System.err.println(USAGE);
                return 1;
            }
        }
        Path replay = Path.of(args[0]);
        Path out = Path.of(args[1]);
        try {
            String id = matchId(replay);
            Path events = out.resolve("events").resolve(id + ".events.jsonl");
            Path match = out.resolve("events").resolve(id + ".match.json");
            Path diagnostics = out.resolve("reports").resolve(id + ".parse.diagnostics.txt");
            Path playerStats = out.resolve("reports").resolve(id + ".player_stats.json");

            ReplayExtractionResult result = new ReplayRunner()
                    .extract(replay, events, match, diagnostics, playerStats, interval);
            System.out.println("status: " + result.status());
            System.out.println("match_id: " + result.metadata().matchId().orElse(id));
            System.out.println("events: " + result.eventCount());
            System.out.println("event_file: " + result.eventsPath());
            if (!result.successful()) {
                System.err.println("ERROR: replay pass is INCOMPLETE; see " + diagnostics);
                return 2;
            }
            return 0;
        } catch (ReplayReadException e) {
            System.err.println("ERROR: " + e.getMessage());
            return 2;
        }
    }

    private static String matchId(Path replay) throws ReplayReadException {
        if (Files.isRegularFile(replay)) {
            String fromHeader = new ReplayMetadataReader().read(replay).matchId().orElse(null);
            if (fromHeader != null && !fromHeader.isBlank()) {
                return fromHeader;
            }
        }
        String name = replay.getFileName().toString();
        int dot = name.indexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
