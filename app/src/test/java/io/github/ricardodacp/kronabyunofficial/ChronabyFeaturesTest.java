package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class ChronabyFeaturesTest {
    @Test public void vibrationAcceptsCountsPatternsSimpleRhythmAndMilliseconds() {
        assertEquals(List.of(150), Vibration.parse(""));
        assertEquals(List.of(150, 100, 150, 100, 150), Vibration.parse("3"));
        assertEquals(List.of(700), Vibration.parse("Long"));
        assertEquals(List.of(300, 150, 600), Vibration.parse("300, 150,600"));
        for (String key : Vibration.PATTERNS) assertNotNull(key, Vibration.parse(key));
        for (String key : Vibration.PRESETS) assertNotNull(key, Vibration.parse(key));
        assertEquals(List.of(180, 170, 180), Vibration.parse("s:2:n:n"));
        assertEquals(List.of(306, 119, 306), Vibration.parse("s:2:n:f"));
        // 120 bpm: eighth notes of 250 ms; "n" vibrates 60 %, "l" 92 %, and rests join the pause before the next one.
        assertEquals(List.of(150, 350, 150, 600, 230), Vibration.parse("r:120:n.n..l"));
        assertEquals("3 strong long buzzes", Vibration.describe("s:3:l:f"));
    }

    @Test public void vibrationRejectsWhatTheWatchCannotPlay() {
        assertNull(Vibration.parse("300,150"));
        assertNull(Vibration.parse("0,100,200"));
        assertNull(Vibration.parse("300,150,5000"));
        assertNull(Vibration.parse("s:0:n:n"));
        assertNull(Vibration.parse("r:20:n"));
        assertNull(Vibration.parse("r:120:...."));
        assertNull(Vibration.parse("forte!"));
    }

    @Test public void longVibrationsAreCutIntoShortCommandsSentOnTime() {
        for (String key : Vibration.PATTERNS) {
            List<Integer> timeline = Vibration.parse(key);
            List<Vibration.Chunk> chunks = Vibration.chunks(timeline);
            int covered = 0;
            for (Vibration.Chunk chunk : chunks) {
                int time = 0;
                int bytes = 1;
                for (int step : chunk.pattern()) { time += step; bytes += Vibration.intBytes(step); }
                assertTrue(key, chunk.pattern().size() % 2 == 1 && chunk.pattern().size() <= Vibration.MAX_ENTRIES);
                assertTrue(key + " time " + time, time <= Vibration.MAX_CHUNK_MS);
                assertTrue(key + " bytes " + bytes, bytes <= Vibration.MAX_CHUNK_BYTES);
                assertTrue(key, chunk.at() >= covered);
                covered = chunk.at() + time;
            }
            assertEquals(key, Vibration.duration(key), covered);
        }
        List<Vibration.Chunk> forte = Vibration.chunks(Vibration.parse("forte"));
        assertEquals(List.of(400, 300, 400), forte.get(0).pattern());
        assertEquals(1400, forte.get(1).at());
        assertEquals(List.of(new Vibration.Chunk(0, List.of(150))), Vibration.chunks(Vibration.parse("1")));
    }

    @Test public void padelReplyBecomesPointsOnTheHands() {
        PadelScore score = PadelScore.parse("Nós 15 - 40 Eles\nJogos 2-1 | Sets 6-4");
        assertEquals("15", score.ours());
        assertEquals("40", score.theirs());
        assertEquals(2, score.gamesOurs());
        assertArrayEquals(new int[]{15, 40}, score.handMarks());
        assertArrayEquals(new int[]{50, 40}, PadelScore.parse("A B AD - 40 C D\nJogos 0-0").handMarks());
    }

    @Test public void padelShowsGamesAtTheStartOfAGameAndTieBreakPoints() {
        PadelScore fresh = PadelScore.parse("Nós 0 - 0 Eles\nJogos 3-2");
        assertTrue(fresh.showsGames());
        assertArrayEquals(new int[]{15, 10}, fresh.handMarks());
        PadelScore tieBreak = PadelScore.parse("Nós 5 - 3 Eles\nTie-break | Jogos 6-6");
        assertTrue(tieBreak.tieBreak());
        assertArrayEquals(new int[]{25, 15}, tieBreak.handMarks());
    }

    @Test public void padelRecognisesRejectedPointsAndFinishedMatches() {
        PadelScore rejected = PadelScore.parse("Ponto não marcado: abre o ecrã do jogo na app.\nNós 15 - 0 Eles\nJogos 0-0");
        assertTrue(rejected.rejected());
        assertEquals("15", rejected.ours());
        PadelScore finished = PadelScore.parse("Vitória de Nós\n6-4 6-3");
        assertTrue(finished.finished());
        assertNull(PadelScore.parse("Page not found"));
    }

    @Test public void padelConfigurationBuildsTheLocalScorerAddress() {
        assertEquals("http://127.0.0.1:8080/c/2/adversario", PadelScore.url("adversario", 2));
        assertArrayEquals(new String[]{"ponto", "1"}, PadelScore.config("ponto"));
        assertThrows(IllegalArgumentException.class, () -> PadelScore.config("ponto 5"));
        assertThrows(IllegalArgumentException.class, () -> PadelScore.config("golo 1"));
    }

    @Test public void scorerLinkUsesWatchButtonNumbersAndReadsItsNotification() {
        assertEquals(1, PadelLink.buttonId("ponto"));
        assertEquals(2, PadelLink.buttonId("adversario"));
        assertEquals(0, PadelLink.buttonId("desfazer"));
        assertEquals(-1, PadelLink.buttonId("resultado"));
        PadelScore score = PadelLink.score(new PhoneNotifications.Packet(PadelLink.PACKAGE, "Nós 30 - 15 Eles", "Jogos 4-3 | Sets 6-4"));
        assertArrayEquals(new int[]{30, 15}, score.handMarks());
        assertEquals(4, score.gamesOurs());
        assertNull(PadelLink.score(new PhoneNotifications.Packet("com.whatsapp", "Nós 30 - 15 Eles", "Jogos 4-3")));
        assertTrue(PadelScore.parse("Nós 0 - 0 Eles\nJogos 0-0").blank());
        assertFalse(PadelScore.parse("Nós 15 - 0 Eles\nJogos 0-0").blank());
        assertFalse(PadelScore.parse("Nós 0 - 0 Eles\nJogos 1-0").blank());
    }

    @Test public void handToolsParseTheirConfiguration() {
        assertArrayEquals(new int[]{15, 45, 8}, WatchTools.handsConfig("15 45"));
        assertArrayEquals(new int[]{0, 59, 20}, WatchTools.handsConfig("0,59,20"));
        assertNull(WatchTools.handsConfig("60 0"));
        assertEquals(90, WatchTools.duration("1:30"));
        assertEquals(300, WatchTools.duration("5m"));
        assertEquals(45, WatchTools.duration("45"));
        assertEquals(60, WatchTools.duration(""));
        assertEquals(-1, WatchTools.duration("abc"));
        assertArrayEquals(new int[]{1, 5}, WatchExtras.durationMarks(65_400));
        assertArrayEquals(new int[]{59, 59}, WatchExtras.durationMarks(10_000_000));
        assertEquals(List.of(90, 270), WatchExtras.markAngles(15, 45));
        assertNull(WatchExtras.markAngles(15, 60));
    }

    @Test public void builtInShortNamesFollowTheActionTheyName() {
        // «Next track» from the built-in profile, then changed to play/pause in the editor.
        Profiles.Action stale = new Profiles.Action("media", "toggle", "Next track");
        assertEquals("", ActionCatalog.relabel(stale).customLabel());
        assertEquals("Music, play or pause", ActionCatalog.relabel(stale).label());
        Profiles.Action fresh = new Profiles.Action("media", "next", "Next track");
        assertEquals(fresh.label(), ActionCatalog.relabel(fresh).label());
        Profiles.Action typed = new Profiles.Action("media", "toggle", "Pause at the gym");
        assertSame(typed, ActionCatalog.relabel(typed));

        assertEquals("Point for them", ActionCatalog.describe(new Profiles.Action("padel", "adversario 1", "")));
        Profiles.Action padel = new Profiles.Action("padel", "desfazer 1", "Point for us");
        assertEquals("Undo point", ActionCatalog.relabel(padel).label());
        Profiles.Action point = new Profiles.Action("padel", "ponto 2", "Point for us");
        assertEquals(point.label(), ActionCatalog.relabel(point).label());
    }

    @Test public void generatedLabelsAreNotPersistedAsUserText() throws Exception {
        Profiles.Action automatic = Profiles.Action.automatic("media", "toggle");
        assertEquals("Music, play or pause", automatic.label());
        var stored = automatic.toJson();
        assertEquals("", stored.getString("label"));
        assertEquals("Music, play or pause", Profiles.Action.fromJson(stored).label());

        Profiles.Action custom = new Profiles.Action("media", "toggle", "Music, play or pause");
        assertEquals(custom, Profiles.Action.fromJson(custom.toJson()));
        assertEquals("Music, play or pause", Profiles.Action.fromJson(custom.toJson()).customLabel());
    }

    @Test public void legacyLabelsThatOnlyShareAnActionNameStayCustom() throws Exception {
        var stored = new org.json.JSONObject()
                .put("type", "media").put("value", "toggle").put("label", "Music, my gym shortcut");
        assertEquals("Music, my gym shortcut", Profiles.Action.fromJson(stored).customLabel());
    }

    @Test public void callModesTellACallInProgress() {
        assertTrue(CallControl.inCall(android.media.AudioManager.MODE_IN_CALL));
        assertTrue(CallControl.inCall(android.media.AudioManager.MODE_IN_COMMUNICATION));
        assertFalse(CallControl.inCall(android.media.AudioManager.MODE_RINGTONE));
        assertFalse(CallControl.inCall(android.media.AudioManager.MODE_NORMAL));
    }

    @Test public void ringingCallBuzzesAgainAfterAPause() {
        assertEquals(3_000L, WatchService.callRepeatInterval("1"));
        assertEquals(3_000L, WatchService.callRepeatInterval("coracao"));
        int telephone = Vibration.duration("telefone");
        assertEquals(Math.max(3_000L, telephone + 1_000L), WatchService.callRepeatInterval("telefone"));
        assertEquals(3_000L, WatchService.callRepeatInterval("2000,100,2000") - 2_100L);
    }
}
