package dev.xiaoye.doraemon.encyclopedia;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Reads the existing book schema, independent of Patchouli classes and client-only APIs. */
public final class EncyclopediaContent {
    public static final String ROOT = "patchouli_books/future_technology_encyclopedia/en_us/";
    public record Category(ResourceLocation id, String name, String description, String icon, int order) {}
    public record Entry(ResourceLocation id, String name, ResourceLocation category, String icon, int order, List<JsonObject> pages,
                        String readerText, boolean readerHidden) {}
    public record Book(List<Category> categories, Map<ResourceLocation, Entry> entries) {
        public List<Entry> index() {
            return entries.values().stream().filter(e -> !e.readerHidden())
                    .sorted(Comparator.comparingInt(Entry::order).thenComparing(e -> e.id().toString())).toList();
        }
    }
    private static final Pattern MACRO = Pattern.compile("\\$\\(([^)]*)\\)");

    public static Book load(ResourceManager manager) throws IOException {
        List<Category> categories = new ArrayList<>();
        Map<ResourceLocation, Entry> entries = new LinkedHashMap<>();
        for (var resource : manager.listResources(ROOT + "categories", id -> id.getPath().endsWith(".json")).entrySet()) {
            if (!resource.getKey().getNamespace().equals(DoraemonGadgets.MOD_ID)) continue;
            try (var reader = resource.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                categories.add(new Category(id(resource.getKey(), "categories"), string(json, "name"),
                        string(json, "description"), string(json, "icon"), order(json)));
            }
        }
        for (var resource : manager.listResources(ROOT + "entries", id -> id.getPath().endsWith(".json")).entrySet()) {
            if (!resource.getKey().getNamespace().equals(DoraemonGadgets.MOD_ID)) continue;
            try (var reader = resource.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                List<JsonObject> pages = new ArrayList<>();
                for (var page : json.getAsJsonArray("pages")) pages.add(page.getAsJsonObject());
                ResourceLocation id = id(resource.getKey(), "entries");
                entries.put(id, new Entry(id, string(json, "name"), ResourceLocation.parse(string(json, "category")),
                        string(json, "icon"), json.has("reader_order") ? json.get("reader_order").getAsInt() : order(json), List.copyOf(pages),
                        string(json, "reader_text"), json.has("reader_hidden") && json.get("reader_hidden").getAsBoolean()));
            }
        }
        categories.sort(Comparator.comparingInt(Category::order).thenComparing(c -> c.id().toString()));
        if (categories.isEmpty() || entries.isEmpty()) throw new IOException("Encyclopedia resources are missing");
        return new Book(List.copyOf(categories), Map.copyOf(entries));
    }

    private static ResourceLocation id(ResourceLocation file, String folder) {
        String path = file.getPath().substring((ROOT + folder + "/").length());
        return ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path.substring(0, path.length() - 5));
    }
    private static int order(JsonObject json) { return json.has("sortnum") ? json.get("sortnum").getAsInt() : 0; }
    public static String string(JsonObject json, String key) { return json.has(key) ? json.get(key).getAsString() : ""; }
    public static ResourceLocation targetId(String target) {
        String path = target.split("#", 2)[0];
        return ResourceLocation.parse(path.contains(":") ? path : DoraemonGadgets.MOD_ID + ":" + path);
    }

    /** Preserve paragraphs and internal links used by the current localized book pages. */
    public static Component format(String text, Function<String, String> keyName) {
        MutableComponent result = Component.empty();
        var matcher = MACRO.matcher(text);
        Style style = Style.EMPTY;
        int from = 0;
        while (matcher.find()) {
            result.append(Component.literal(text.substring(from, matcher.start())).withStyle(style));
            String token = matcher.group(1);
            if (token.equals("br") || token.equals("br2")) result.append(Component.literal(token.equals("br2") ? "\n\n" : "\n"));
            else if (token.equals("li")) result.append(Component.literal("\n- "));
            else if (token.startsWith("l:")) style = style.withColor(0x176CB0).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, token.substring(2)));
            else if (token.equals("/l") || token.equals("reset")) style = Style.EMPTY;
            else if (token.equals("bold")) style = style.withBold(true);
            else if (token.equals("o") || token.equals("italic")) style = style.withItalic(true);
            else if (token.startsWith("k:")) result.append(Component.literal(keyName.apply(token.substring(2))).withStyle(style));
            from = matcher.end();
        }
        return result.append(Component.literal(text.substring(from)).withStyle(style));
    }
    private EncyclopediaContent() {}
}
