package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;

/** Checks the string resources for every language offered by the app. */
public class TranslationsTest {
    private static final Pattern ARG = Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(<]*\\d*(?:\\.\\d+)?[a-zA-Z]");
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private static File res() {
        File res = new File("src/main/res");
        return res.isDirectory() ? res : new File("app/src/main/res");
    }

    private static Element document(File file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(file).getDocumentElement();
    }

    private static List<Element> elements(Element root) {
        List<Element> items = new ArrayList<>();
        for (var child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element) items.add(element);
        }
        return items;
    }

    private static Map<String, Map<String, String>> read(String folder, boolean translatableOnly) throws Exception {
        Map<String, Map<String, String>> texts = new TreeMap<>();
        File[] files = new File(res(), folder).listFiles((dir, name) -> name.endsWith(".xml"));
        assertNotNull(folder, files);
        for (File file : files) {
            for (Element resource : elements(document(file))) {
                String name = resource.getAttribute("name");
                if (translatableOnly && "false".equals(resource.getAttribute("translatable"))) continue;
                if ("string".equals(resource.getTagName())) {
                    assertNull("Repeated " + name, texts.put(name, Map.of("", resource.getTextContent())));
                } else if ("plurals".equals(resource.getTagName())) {
                    Map<String, String> quantities = new TreeMap<>();
                    for (Element item : elements(resource)) {
                        assertNull("Repeated quantity in " + name, quantities.put(item.getAttribute("quantity"), item.getTextContent()));
                    }
                    assertTrue("No other quantity in " + name, quantities.containsKey("other"));
                    assertNull("Repeated " + name, texts.put(name, quantities));
                }
            }
        }
        return texts;
    }

    private static Set<String> args(String text) {
        return ARG.matcher(text.replace("%%", "")).results().map(MatchResult::group)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<String> translationFolders(Locale locale) {
        String language = "values-" + locale.getLanguage();
        List<String> folders = new ArrayList<>();
        folders.add(language);
        if (!locale.getScript().isEmpty()) folders.add("values-b+" + locale.getLanguage() + "+" + locale.getScript());
        if (!locale.getCountry().isEmpty() && locale.getScript().isEmpty()) folders.add(language + "-r" + locale.getCountry());
        if (locale.toLanguageTag().contains("-")) folders.add("values-b+" + locale.toLanguageTag().replace('-', '+'));
        return folders.stream().distinct().filter(folder -> new File(res(), folder).isDirectory()).collect(Collectors.toList());
    }

    @Test public void offeredLanguagesCoverTheDefaultStringsAndPlaceholderTypes() throws Exception {
        Map<String, Map<String, String>> english = read("values", true);
        assertTrue(english.size() > 500);
        Set<String> offered = new HashSet<>();
        for (Element language : elements(document(new File(res(), "xml/locales_config.xml")))) {
            String tag = language.getAttributeNS(ANDROID_NS, "name");
            Locale locale = Locale.forLanguageTag(tag);
            assertFalse("Invalid locale tag " + tag, locale.getLanguage().isEmpty());
            assertTrue("Repeated language " + tag, offered.add(locale.toLanguageTag()));
            if (locale.equals(Locale.ENGLISH)) continue;
            List<String> folders = translationFolders(locale);
            assertFalse("No resources for " + tag, folders.isEmpty());
            Map<String, Map<String, String>> translated = new TreeMap<>();
            for (String folder : folders) translated.putAll(read(folder, false));
            assertEquals("Resource coverage in " + tag, english.keySet(), translated.keySet());
            for (var resource : english.entrySet()) {
                var defaults = resource.getValue();
                var localized = translated.get(resource.getKey());
                assertEquals(resource.getKey() + " type in " + tag, defaults.containsKey(""), localized.containsKey(""));
                for (var form : localized.entrySet()) {
                    String pattern = defaults.getOrDefault(form.getKey(), defaults.get("other"));
                    assertEquals(resource.getKey() + " " + form.getKey() + " in " + tag, args(pattern), args(form.getValue()));
                }
            }
        }
        assertTrue("Default English is missing from language settings", offered.contains("en"));
    }

    /** CLDR gives these languages a "many" form (large and compact numbers); Android falls back badly without it. */
    @Test public void pluralsHaveEveryQuantityTheLanguageUses() throws Exception {
        for (String folder : List.of("values-pt", "values-es", "values-fr")) {
            for (var resource : read(folder, false).entrySet()) {
                if (resource.getValue().containsKey("")) continue;
                assertTrue(resource.getKey() + " has no many quantity in " + folder,
                        resource.getValue().keySet().containsAll(Set.of("one", "many", "other")));
            }
        }
    }

    @Test public void textReadsTheEnglishResources() {
        assertEquals("Watch commands", Text.get(R.string.commands_title));
        assertEquals("Synced at 10:30", Text.get(R.string.steps_synced_at, "10:30"));
        assertEquals("1 pulse", Text.plural(R.plurals.vibration_pulses, 1));
        assertEquals("3 pulses", Text.plural(R.plurals.vibration_pulses, 3));
        assertEquals("Zoë and 2 more", Text.plural(R.plurals.quiet_name_and_more, 2, "Zoë"));
        assertEquals("1 step", Text.plural(R.plurals.steps_value, 1, "1"));
        assertEquals("1,234 steps", Text.plural(R.plurals.steps_value, 1234, "1,234"));
    }
}
