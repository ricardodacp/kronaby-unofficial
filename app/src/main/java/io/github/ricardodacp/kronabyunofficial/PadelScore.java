package io.github.ricardodacp.kronabyunofficial;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text reply of the padel scorer app, which is in Portuguese ("Nós 15 - 30 Eles\nJogos 2-1 | Sets 6-4")
 * and turns it into main-dial hand positions, as minute marks (0–59).
 */
record PadelScore(String ours, String theirs, int gamesOurs, int gamesTheirs, boolean tieBreak, boolean finished,
                  boolean rejected) {
    static final String[] COMMANDS = {"ponto", "adversario", "desfazer", "resultado"};
    private static final int[] COMMAND_NAMES = {R.string.padel_point_us, R.string.padel_point_them, R.string.padel_undo,
            R.string.padel_show_score};

    /** The name of {@link #COMMANDS}[index]. */
    static String commandName(int index) { return Text.get(COMMAND_NAMES[index]); }

    static java.util.List<String> commandNames() {
        java.util.List<String> names = new java.util.ArrayList<>(COMMAND_NAMES.length);
        for (int i = 0; i < COMMAND_NAMES.length; i++) names.add(commandName(i));
        return names;
    }

    private static final Pattern POINTS = Pattern.compile("(\\S+) - (\\S+)");
    private static final Pattern GAMES = Pattern.compile("(\\d+)-(\\d+)");

    static PadelScore parse(String reply) {
        if (reply == null || reply.isBlank()) return null;
        String text = reply.replace("\r", "").trim();
        // The scorer's own words for a refused point.
        boolean rejected = text.startsWith("Ponto não marcado");
        String[] lines = text.split("\n");
        int first = rejected && lines.length > 1 ? 1 : 0;
        if (lines.length < first + 2) return rejected ? new PadelScore("", "", 0, 0, false, false, true) : null;
        String pointsLine = lines[first].trim();
        String gamesLine = lines[first + 1].trim();
        boolean tieBreak = gamesLine.toLowerCase(Locale.ROOT).contains("tie-break");
        Matcher games = GAMES.matcher(gamesLine);
        int gamesOurs = 0;
        int gamesTheirs = 0;
        boolean gamesFound = games.find();
        if (gamesFound) {
            gamesOurs = Integer.parseInt(games.group(1));
            gamesTheirs = Integer.parseInt(games.group(2));
        }
        Matcher points = POINTS.matcher(pointsLine);
        String ours = null;
        String theirs = null;
        // The team names come first and last, so the score sits around the last " - ".
        while (points.find()) {
            if (pointValue(points.group(1), tieBreak) >= 0 && pointValue(points.group(2), tieBreak) >= 0) {
                ours = points.group(1);
                theirs = points.group(2);
            }
        }
        if (ours == null) {
            // A finished match shows the winner on the first line.
            return gamesFound ? new PadelScore("", "", gamesOurs, gamesTheirs, false, true, rejected) : null;
        }
        return new PadelScore(ours, theirs, gamesOurs, gamesTheirs, tieBreak, false, rejected);
    }

    /** Hour hand = us, minute hand = them. At 0-0 the hands show the games of the current set instead. */
    int[] handMarks() {
        if (finished || (pointValue(ours, tieBreak) == 0 && pointValue(theirs, tieBreak) == 0)) {
            return new int[]{gameMark(gamesOurs), gameMark(gamesTheirs)};
        }
        return new int[]{pointMark(ours, tieBreak), pointMark(theirs, tieBreak)};
    }

    /** Start of a match: no points and no games, so there is nothing worth moving the hands for. */
    boolean blank() {
        return !finished && gamesOurs == 0 && gamesTheirs == 0
                && pointValue(ours, tieBreak) == 0 && pointValue(theirs, tieBreak) == 0;
    }

    boolean showsGames() {
        return finished || (pointValue(ours, tieBreak) == 0 && pointValue(theirs, tieBreak) == 0);
    }

    String summary() {
        if (rejected && ours.isEmpty()) return Text.get(R.string.padel_rejected_open_match);
        String prefix = rejected ? Text.get(R.string.padel_rejected) + " · " : "";
        if (finished) return prefix + Text.get(R.string.padel_match_over);
        return prefix + Text.get(R.string.padel_summary, ours + "-" + theirs, gamesOurs + "-" + gamesTheirs) + (tieBreak ? " · tie-break" : "");
    }

    static int pointMark(String label, boolean tieBreak) {
        int value = pointValue(label, tieBreak);
        if (value < 0) return 0;
        if (tieBreak) return Math.min(value, 11) * 5;
        return switch (value) {
            case 15 -> 15;
            case 30 -> 30;
            case 40 -> 40;
            case 50 -> 50;
            default -> 0;
        };
    }

    static int gameMark(int games) {
        return Math.max(0, Math.min(games, 11)) * 5;
    }

    /** 0, 15, 30, 40, 50 (advantage) for normal games; the point count in a tie-break; -1 when unknown. */
    static int pointValue(String label, boolean tieBreak) {
        if (label == null) return -1;
        String value = label.trim().toUpperCase(Locale.ROOT);
        if (value.equals("AD") || value.equals("V") || value.equals("VA")) return 50;
        if (!value.matches("\\d{1,2}")) return -1;
        int number = Integer.parseInt(value);
        if (tieBreak) return number;
        return number == 0 || number == 15 || number == 30 || number == 40 ? number : -1;
    }

    static String url(String command, int slot) {
        if (slot < 1 || slot > 4) throw new IllegalArgumentException(Text.get(R.string.padel_slot_range));
        String base = "http://127.0.0.1:8080/c/" + slot + "/";
        return switch (command) {
            case "ponto", "adversario", "desfazer", "resultado" -> base + command;
            default -> throw new IllegalArgumentException(Text.get(R.string.padel_commands));
        };
    }

    /** Value of a padel action: "ponto 1" → command and scorer slot. */
    static String[] config(String value) {
        String[] parts = (value == null ? "" : value.trim().toLowerCase(Locale.ROOT)).split("\\s+");
        String command = parts[0].isEmpty() ? "resultado" : parts[0];
        int slot = 1;
        if (parts.length > 1) {
            try { slot = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) { slot = -1; }
        }
        url(command, slot);
        return new String[]{command, Integer.toString(slot)};
    }
}
