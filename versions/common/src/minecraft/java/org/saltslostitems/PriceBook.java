package org.saltslostitems;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Server-owned price overrides. Registry lookups are deferred until mod registration is complete. */
final class PriceBook {
    private static final String EMPTY = """
            {
              "items": {},
              "tags": {},
              "blacklist": []
            }
            """;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> FIELDS = Set.of("emeralds", "quantity", "secondary_item",
            "secondary_amount", "min_trade_amount", "max_trade_amount", "recovery_cost");
    private static volatile PriceBook current = new PriceBook();
    private final Map<String, Rule> items = new LinkedHashMap<>();
    private final Map<String, Rule> tags = new LinkedHashMap<>();
    private final Set<String> blacklist = new HashSet<>();
    private final Set<String> excludedTags = new HashSet<>();

    // Zero leaves a price or size automatic. A zero recovery contribution can be explicitly requested.
    record Rule(double emeralds, int quantity, String secondaryItem, int secondaryAmount,
                int minimum, int maximum, double recoveryCost) {
        static final Rule AUTO = new Rule(0, 1, null, 0, 0, 0, -1);

        boolean validPayment(ItemStack result) {
            if (secondaryItem == null) return true;
            if (!ConfigItems.usable(secondaryItem)) return false;
            var item = ConfigItems.resolveItem(secondaryItem, Items.AIR);
            return item != result.getItem() && item != Items.EMERALD
                    && secondaryAmount <= item.getDefaultInstance().getMaxStackSize();
        }

        ItemStack secondary() {
            return secondaryItem == null ? ItemStack.EMPTY
                    : new ItemStack(ConfigItems.resolveItem(secondaryItem, Items.AIR), secondaryAmount);
        }
    }

    static void load(Path file) {
        try {
            if (Files.notExists(file)) AtomicFiles.write(file, EMPTY);
            current = parse(Files.readString(file));
        } catch (IOException | RuntimeException ex) {
            SaltsLostItems.LOGGER.error("Could not load {}. Keeping the previous item prices and leaving the file intact.", file, ex);
        }
    }

    static PriceBook parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        check(Set.of("items", "tags", "blacklist").containsAll(root.keySet()), "Unknown price section");
        PriceBook book = new PriceBook();
        readRules(root, "items", book.items);
        readRules(root, "tags", book.tags);
        if (root.has("blacklist")) {
            for (JsonElement value : root.getAsJsonArray("blacklist")) {
                String key = value.getAsString();
                if (key.startsWith("#")) book.excludedTags.add(id(key.substring(1)));
                else book.blacklist.add(id(key));
            }
        }
        return book;
    }

    private static void readRules(JsonObject root, String section, Map<String, Rule> rules) {
        if (!root.has(section)) return;
        for (var entry : root.getAsJsonObject(section).entrySet()) {
            String name = id(entry.getKey());
            JsonObject values = entry.getValue().getAsJsonObject();
            check(FIELDS.containsAll(values.keySet()), "Unknown price field for " + name);
            double price = number(values, "emeralds", 0, 0.000001, 64);
            int quantity = integer(values, "quantity", 1);
            int min = integer(values, "min_trade_amount", 0);
            int max = integer(values, "max_trade_amount", 0);
            check(max == 0 || min <= max, "Invalid trade range for " + name);
            if (min == 0 && max == 0 && values.has("quantity")) min = max = quantity;
            double recovery = number(values, "recovery_cost", -1, 0, 1000000);
            String second = values.has("secondary_item") ? id(values.get("secondary_item").getAsString()) : null;
            check(second != null || !values.has("secondary_amount"), "Missing secondary_item for " + name);
            int amount = integer(values, "secondary_amount", 1);
            rules.put(name, new Rule(price, quantity, second, amount, min, max, recovery));
        }
    }

    private static String id(String name) {
        check(ID.matcher(name).matches(), "Invalid item or tag ID " + name);
        return name;
    }

    private static int integer(JsonObject values, String field, int fallback) {
        double n = number(values, field, fallback, 1, 64);
        check(n == (int) n, "Expected a whole number for " + field);
        return (int) n;
    }

    private static double number(JsonObject values, String field, double fallback, double min, double max) {
        if (!values.has(field)) return fallback;
        var value = values.getAsJsonPrimitive(field);
        check(value.isNumber(), "Expected a number for " + field);
        double number = value.getAsDouble();
        check(number >= min && number <= max, "Out of range " + field);
        return number;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    static PriceBook current() {
        return current;
    }

    static String key(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    static Set<String> tags(ItemStack stack) {
        Set<String> names = new HashSet<>();
        stack.getItem().builtInRegistryHolder().tags().forEach(tag -> names.add(tag.location().toString()));
        return names;
    }

    Rule rule(String name, Set<String> itemTags) {
        Rule exact = items.get(name);
        if (exact != null) return exact;
        for (var entry : tags.entrySet()) {
            if (itemTags.contains(entry.getKey())) return entry.getValue();
        }
        return Rule.AUTO;
    }

    /** Filtering the entire market must not require inspecting attributes or container contents. */
    boolean allows(ItemStack stack, String name) {
        if (blacklist.contains(name)) return false;
        if (tags.isEmpty() && excludedTags.isEmpty()) return items.getOrDefault(name, Rule.AUTO).validPayment(stack);
        Set<String> itemTags = tags(stack);
        return java.util.Collections.disjoint(itemTags, excludedTags) && rule(name, itemTags).validPayment(stack);
    }
}
