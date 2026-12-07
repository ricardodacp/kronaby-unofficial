package pt.ricardo.pulsowatch;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/** Every English text has a Portuguese translation with the same placeholders, and nothing extra. */
public class TranslationsTest {
    private static final Pattern STRING = Pattern.compile("<string name=\"([^\"]+)\"( translatable=\"false\")?>(.*?)</string>", Pattern.DOTALL);
    private static final Pattern PLURAL = Pattern.compile("<plurals name=\"([^\"]+)\">(.*?)</plurals>", Pattern.DOTALL);
    private static final Pattern ARG = Pattern.compile("%(\\d+)\\$[sd]");

    private static File res() {
        File res = new File("src/main/res");
        return res.isDirectory() ? res : new File("app/src/main/res");
    }

    private static Map<String, String> read(String folder, boolean translatableOnly) throws Exception {
        Map<String, String> texts = new TreeMap<>();
        File[] files = new File(res(), folder).listFiles((dir, name) -> name.startsWith("strings") && name.endsWith(".xml"));
        assertNotNull(folder, files);
        for (File file : files) {
            String xml = new String(Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            Matcher string = STRING.matcher(xml);
            while (string.find()) {
                if (translatableOnly && string.group(2) != null) continue;
                assertNull("Repeated " + string.group(1), texts.put(string.group(1), string.group(3)));
            }
            Matcher plural = PLURAL.matcher(xml);
            while (plural.find()) assertNull("Repeated " + plural.group(1), texts.put(plural.group(1), plural.group(2)));
        }
        return texts;
    }

    private static TreeSet<String> args(String text) {
        TreeSet<String> args = new TreeSet<>();
        Matcher arg = ARG.matcher(text);
        while (arg.find()) args.add(arg.group(0));
        return args;
    }

    @Test public void portugueseCoversEveryEnglishTextWithTheSamePlaceholders() throws Exception {
        Map<String, String> english = read("values", true);
        Map<String, String> portuguese = read("values-pt", false);
        assertTrue(english.size() > 500);
        for (Map.Entry<String, String> text : english.entrySet()) {
            String translation = portuguese.get(text.getKey());
            assertNotNull("No Portuguese for " + text.getKey(), translation);
            assertEquals("Placeholders of " + text.getKey(), args(text.getValue()), args(translation));
        }
        for (String key : portuguese.keySet()) assertTrue("Portuguese only: " + key, english.containsKey(key));
    }

    @Test public void textReadsTheEnglishResources() {
        assertEquals("Watch commands", Text.get(R.string.commands_title));
        assertEquals("Synced at 10:30", Text.get(R.string.steps_synced_at, "10:30"));
        assertEquals("1 pulse", Text.plural(R.plurals.vibration_pulses, 1));
        assertEquals("3 pulses", Text.plural(R.plurals.vibration_pulses, 3));
        assertEquals("Zoë and 2 more", Text.plural(R.plurals.quiet_name_and_more, 2, "Zoë"));
    }
}
