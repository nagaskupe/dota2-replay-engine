package dev.dotaanal.model.match;

import java.util.Locale;

/** The two teams in a Dota match. */
public enum Team {
    RADIANT("radiant"),
    DIRE("dire");

    private final String jsonValue;

    Team(String jsonValue) {
        this.jsonValue = jsonValue;
    }

    public String jsonValue() {
        return jsonValue;
    }

    /** Converts the team number observed in Source 2 player/hero entities. */
    public static Team fromDotaTeamNumber(int teamNumber) {
        return switch (teamNumber) {
            case 2 -> RADIANT;
            case 3 -> DIRE;
            default -> throw new IllegalArgumentException(
                    "team number is not a playable Source 2 team: " + teamNumber);
        };
    }

    public static Team fromJsonValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("team is null");
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "radiant" -> RADIANT;
            case "dire" -> DIRE;
            default -> throw new IllegalArgumentException("unknown team: " + value);
        };
    }
}
