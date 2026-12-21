package org.saltslostitems;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Disk settings for this installation. Only a successful explicit edit replaces an existing file. */
public final class LostItemsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile ConfigData config = new ConfigData();
    private static volatile RecoveryRules rules = new RecoveryRules(config);

    private LostItemsConfig() {}

    public static void load() {
        Path path = configPath();
        Path source = LegacyData.configSource(path);
        ConfigData draft = new ConfigData();
        boolean create = Files.notExists(source);
        if (!create) {
            try {
                ConfigData parsed = GSON.fromJson(Files.readString(source), ConfigData.class);
                if (parsed == null) throw new IllegalArgumentException("Empty config");
                draft = parsed;
                create = !source.equals(path);
            } catch (IOException | RuntimeException ex) {
                SaltsLostItems.LOGGER.error("Could not read {}. Using defaults and leaving the file intact.", source, ex);
            }
        }
        install(draft);
        if (create) save(draft);
    }

    public static boolean apply(ConfigData draft) {
        if (validationError(draft) != null || !save(draft)) return false;
        install(draft);
        return true;
    }

    private static void install(ConfigData draft) {
        // Gson accepts quoted non-finite doubles on input but cannot send those values to a client.
        if (!Double.isFinite(draft.recoveryCostMultiplier)) draft.recoveryCostMultiplier = 1.0;
        config = draft.copy();
        rules = new RecoveryRules(draft);
    }

    private static Path configPath() {
        return SaltsLostItems.configDirectory().resolve(SaltsLostItems.MOD_ID + ".json");
    }

    private static boolean save(ConfigData draft) {
        try {
            AtomicFiles.write(configPath(), GSON.toJson(draft));
            return true;
        } catch (IOException | RuntimeException ex) {
            SaltsLostItems.LOGGER.error("Could not save settings to {}", configPath(), ex);
            return false;
        }
    }

    public static ConfigData copy() { return config.copy(); }
    public static RecoveryRules rules() { return rules; }
    static String encode() { return GSON.toJson(config); }
    static RecoveryRules decode(String json) {
        return new RecoveryRules(GSON.fromJson(json, ConfigData.class));
    }

    public static boolean isRecoveryEnabled() { return rules.isRecoveryEnabled(); }
    public static boolean hasTraderFeatures() {
        RecoveryRules current = rules;
        return current.isRecoveryEnabled() || current.isIdleDroppedItemsLootTableEnabled();
    }
    public static boolean isFetchEnabled() { return rules.isFetchEnabled(); }
    public static boolean isBurnedFetchEnabled() { return rules.isBurnedFetchEnabled(); }
    public static boolean isVoidFetchEnabled() { return rules.isVoidFetchEnabled(); }
    public static boolean isIdleDroppedItemsLootTableEnabled() { return rules.isIdleDroppedItemsLootTableEnabled(); }

    /** Called after registries have loaded, including modded items. */
    public static String validationError(ConfigData data) {
        if (!ConfigItems.usable(data.deathLootPaymentItem)) return "Choose a valid payment item.";
        if (!ConfigItems.usable(data.journeyCustomItem)) return "Choose a valid journey item.";
        if (!ConfigItems.usable(data.burnedFetchItem)) return "Choose a valid burned loot supply.";
        if (!ConfigItems.usable(data.voidFetchItem)) return "Choose a valid void loot supply.";
        RecoveryRules rules = new RecoveryRules(data);
        if (!ConfigItems.validPotion(rules.journeyCustomItem(), data.journeyCustomPotion)) return "Choose a valid journey potion.";
        if (!ConfigItems.validPotion(rules.burnedFetchItem(), data.burnedFetchPotion)) return "Choose a valid burned loot potion.";
        if (!ConfigItems.validPotion(rules.voidFetchItem(), data.voidFetchPotion)) return "Choose a valid void loot potion.";
        if (data.deathLootPaymentAmount < 1 || data.deathLootPaymentAmount > 99) return "Fixed cost must be 1 to 99.";
        if (data.minimumRecoveryCost < 1 || data.maximumRecoveryCost > 99 || data.minimumRecoveryCost > data.maximumRecoveryCost)
            return "Use a minimum and maximum cost between 1 and 99, in order.";
        if (!Double.isFinite(data.recoveryCostMultiplier) || data.recoveryCostMultiplier <= 0)
            return "Cost multiplier must be a positive number.";
        int required = data.dynamicRecoveryCost ? data.maximumRecoveryCost : data.deathLootPaymentAmount;
        int limit = rules.paymentLimit();
        if (required > limit)
            return (data.dynamicRecoveryCost ? "Maximum cost" : "Fixed cost") + " must fit one stack (" + limit + ").";
        if (data.journeyFoodAmount < 1 || data.journeyFoodAmount > 64) return "Food amount must be 1 to 64.";
        if (data.journeyCustomAmount < 1 || data.journeyCustomAmount > rules.journeyCustomItem().getDefaultInstance().getMaxStackSize())
            return "Journey supplies must fit one stack.";
        if (data.burnedFetchAmount != rules.burnedFetchAmount()) return "Burned loot supplies must fit one stack.";
        if (data.voidFetchAmount != rules.voidFetchAmount()) return "Void loot supplies must fit one stack.";
        return null;
    }

    /**
     * Raw JSON-backed configuration values.
     *
     * <p>Fields remain public so Gson can populate them without a custom adapter. Gameplay code
     * should use the normalized static getters on {@link LostItemsConfig} instead of reading these
     * fields directly.</p>
     */
    public static final class ConfigData {
        @SerializedName("recovery_enabled")
        public boolean recoveryEnabled = true;

        @SerializedName("death_loot_payment_item")
        public String deathLootPaymentItem = "minecraft:emerald";

        @SerializedName("death_loot_payment_amount")
        public int deathLootPaymentAmount = 10;

        @SerializedName("dynamic_recovery_cost")
        public boolean dynamicRecoveryCost = true;

        @SerializedName("minimum_recovery_cost")
        public int minimumRecoveryCost = 5;

        @SerializedName("maximum_recovery_cost")
        public int maximumRecoveryCost = 64;

        @SerializedName("recovery_cost_multiplier")
        public double recoveryCostMultiplier = 1.0;

        @SerializedName("include_container_contents")
        public boolean includeContainerContents = true;

        @SerializedName("account_for_durability")
        public boolean accountForDurability = true;

        @SerializedName("account_for_enchantments")
        public boolean accountForEnchantments = true;

        @SerializedName("idle_dropped_items_loot_table_enabled")
        public boolean idleDroppedItemsLootTableEnabled = true;

        @SerializedName("fetch_enabled")
        public boolean fetchEnabled = true;

        @SerializedName("use_food_for_fetch_journey")
        public boolean useFoodForJourney = true;

        @SerializedName("journey_food_amount")
        public int journeyFoodAmount = 8;

        @SerializedName("journey_custom_item")
        public String journeyCustomItem = "minecraft:cooked_beef";

        @SerializedName("journey_custom_potion")
        public String journeyCustomPotion = "minecraft:water";

        @SerializedName("journey_custom_amount")
        public int journeyCustomAmount = 8;

        @SerializedName("burned_items_retrievable")
        public boolean burnedItemsRetrievable = true;

        @SerializedName("burned_fetch_item")
        public String burnedFetchItem = "minecraft:potion";

        @SerializedName("burned_fetch_potion")
        public String burnedFetchPotion = "minecraft:fire_resistance";

        @SerializedName("burned_fetch_amount")
        public int burnedFetchAmount = 1;

        @SerializedName("void_lost_items_retrievable")
        public boolean voidLostItemsRetrievable = true;

        @SerializedName("void_fetch_item")
        public String voidFetchItem = "minecraft:ender_pearl";

        @SerializedName("void_fetch_potion")
        public String voidFetchPotion = "minecraft:water";

        @SerializedName("void_fetch_amount")
        public int voidFetchAmount = 2;

        /**
         * Creates a detached copy for UI editing.
         *
         * @return copied config data with the same raw values
         */
        public ConfigData copy() {
            ConfigData copy = new ConfigData();
            copyTo(copy);
            return copy;
        }

        /** Reset the editor's existing draft without invalidating its widget bindings. */
        public void copyTo(ConfigData copy) {
            copy.recoveryEnabled = this.recoveryEnabled;
            copy.deathLootPaymentItem = this.deathLootPaymentItem;
            copy.deathLootPaymentAmount = this.deathLootPaymentAmount;
            copy.dynamicRecoveryCost = this.dynamicRecoveryCost;
            copy.minimumRecoveryCost = this.minimumRecoveryCost;
            copy.maximumRecoveryCost = this.maximumRecoveryCost;
            copy.recoveryCostMultiplier = this.recoveryCostMultiplier;
            copy.includeContainerContents = this.includeContainerContents;
            copy.accountForDurability = this.accountForDurability;
            copy.accountForEnchantments = this.accountForEnchantments;
            copy.idleDroppedItemsLootTableEnabled = this.idleDroppedItemsLootTableEnabled;
            copy.fetchEnabled = this.fetchEnabled;
            copy.useFoodForJourney = this.useFoodForJourney;
            copy.journeyFoodAmount = this.journeyFoodAmount;
            copy.journeyCustomItem = this.journeyCustomItem;
            copy.journeyCustomPotion = this.journeyCustomPotion;
            copy.journeyCustomAmount = this.journeyCustomAmount;
            copy.burnedItemsRetrievable = this.burnedItemsRetrievable;
            copy.burnedFetchItem = this.burnedFetchItem;
            copy.burnedFetchPotion = this.burnedFetchPotion;
            copy.burnedFetchAmount = this.burnedFetchAmount;
            copy.voidLostItemsRetrievable = this.voidLostItemsRetrievable;
            copy.voidFetchItem = this.voidFetchItem;
            copy.voidFetchPotion = this.voidFetchPotion;
            copy.voidFetchAmount = this.voidFetchAmount;
        }
    }
}
