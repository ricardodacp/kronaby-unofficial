package io.github.ricardodacp.kronabyunofficial;

import java.io.File;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Lets {@link Text} work in unit tests: reads the English strings and plurals from res/values/*.xml. */
public final class TestText implements BiFunction<Integer, Integer, String> {
    private final Map<String, String> strings = new HashMap<>();
    private final Map<String, Map<String, String>> plurals = new HashMap<>();
    private final Map<Integer, String> stringNames = new HashMap<>();
    private final Map<Integer, String> pluralNames = new HashMap<>();

    public TestText() throws Exception {
        File values = new File("src/main/res/values");
        if (!values.isDirectory()) values = new File("app/src/main/res/values");
        File[] files = values.listFiles((dir, name) -> name.endsWith(".xml"));
        if (files == null) throw new IllegalStateException("No res/values from " + new File(".").getAbsolutePath());
        for (File file : files) {
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
            NodeList list = document.getElementsByTagName("string");
            for (int i = 0; i < list.getLength(); i++) {
                Element element = (Element) list.item(i);
                strings.put(element.getAttribute("name"), unescape(element.getTextContent()));
            }
            NodeList pluralList = document.getElementsByTagName("plurals");
            for (int i = 0; i < pluralList.getLength(); i++) {
                Element element = (Element) pluralList.item(i);
                Map<String, String> items = new HashMap<>();
                NodeList children = element.getElementsByTagName("item");
                for (int j = 0; j < children.getLength(); j++) {
                    Element item = (Element) children.item(j);
                    items.put(item.getAttribute("quantity"), unescape(item.getTextContent()));
                }
                plurals.put(element.getAttribute("name"), items);
            }
        }
        for (Field field : R.string.class.getFields()) stringNames.put(field.getInt(null), field.getName());
        try {
            for (Field field : Class.forName(R.class.getName() + "$plurals").getFields()) {
                pluralNames.put(field.getInt(null), field.getName());
            }
        } catch (ClassNotFoundException none) {
            // No <plurals> in the app yet.
        }
    }

    @Override public String apply(Integer id, Integer count) {
        if (count == null) {
            String value = strings.get(stringNames.get(id));
            if (value == null) throw new IllegalArgumentException("Unknown string " + id);
            return value;
        }
        Map<String, String> items = plurals.get(pluralNames.get(id));
        if (items == null) throw new IllegalArgumentException("Unknown plural " + id);
        String value = count == 1 && items.containsKey("one") ? items.get("one") : items.get("other");
        if (value == null) throw new IllegalArgumentException("Plural " + id + " has no other");
        return value;
    }

    private static String unescape(String raw) {
        String text = raw;
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) text = text.substring(1, text.length() - 1);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(++i);
                out.append(switch (next) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    default -> next;
                });
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
