package gtnhqol.bogosorter.sort;

import gtnhqol.bogosorter.BogoSorterExtras;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
//#if 1.20.1
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.enchantment.Enchantment;
//#else
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
//#endif
//#if <=1.21.1
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
//#endif
//#if >26.2
import java.util.Optional;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
//#endif

/** What the sort rules and auto refill read from a stack, which differs between versions. */
public final class Stacks {

    private Stacks() {
    }

    /** The same item, damage and data: what GTNH merges. */
    public static boolean same(ItemStack a, ItemStack b) {
        //#if 1.20.1
        return ItemStack.isSameItemSameTags(a, b);
        //#else
        return ItemStack.isSameItemSameComponents(a, b);
        //#endif
    }

    /** The stack's data without its damage (GTNH's NBT tag, where damage is not data), or null when it has none. */
    public static CompoundTag data(ItemStack stack, ServerLevel level) {
        //#if 1.20.1
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        tag = tag.copy();
        tag.remove("Damage");
        return tag.isEmpty() ? null : tag;
        //#else
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return null;
        Tag tag = DataComponentPatch.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), patch)
                .result().orElse(null);
        if (!(tag instanceof CompoundTag compound)) return null;
        compound.remove("minecraft:damage");
        return compound.isEmpty() ? null : compound;
        //#endif
    }

    /**
     * 1.7.10's enchantment numbers, which GTNH sorts by; modern registries are numbered differently (from 1.21 by name).
     * Those added up to 1.12 have the number they had then, later ones follow in the order they came.
     */
    private static final Map<String, Integer> ENCHANTMENT_NUMBERS = Map.ofEntries(
            Map.entry("protection", 0), Map.entry("fire_protection", 1), Map.entry("feather_falling", 2),
            Map.entry("blast_protection", 3), Map.entry("projectile_protection", 4), Map.entry("respiration", 5),
            Map.entry("aqua_affinity", 6), Map.entry("thorns", 7), Map.entry("depth_strider", 8),
            Map.entry("frost_walker", 9), Map.entry("binding_curse", 10), Map.entry("sharpness", 16),
            Map.entry("smite", 17), Map.entry("bane_of_arthropods", 18), Map.entry("knockback", 19),
            Map.entry("fire_aspect", 20), Map.entry("looting", 21), Map.entry("sweeping", 22),
            Map.entry("sweeping_edge", 22), Map.entry("efficiency", 32), Map.entry("silk_touch", 33),
            Map.entry("unbreaking", 34), Map.entry("fortune", 35), Map.entry("power", 48), Map.entry("punch", 49),
            Map.entry("flame", 50), Map.entry("infinity", 51), Map.entry("luck_of_the_sea", 61), Map.entry("lure", 62),
            Map.entry("loyalty", 65), Map.entry("impaling", 66), Map.entry("riptide", 67), Map.entry("channeling", 68),
            Map.entry("mending", 70), Map.entry("vanishing_curse", 71), Map.entry("multishot", 72),
            Map.entry("quick_charge", 73), Map.entry("piercing", 74), Map.entry("soul_speed", 75),
            Map.entry("swift_sneak", 76), Map.entry("density", 77), Map.entry("breach", 78),
            Map.entry("wind_burst", 79), Map.entry("lunge", 80));

    /** Vanilla's by the table above; other mods' after them, in the registry's order. */
    private static int enchantmentNumber(String id, int registryNumber) {
        Integer number = id.startsWith("minecraft:") ? ENCHANTMENT_NUMBERS.get(id.substring("minecraft:".length())) : null;
        return number != null ? number : 256 + registryNumber;
    }

    /**
     * The damage GTNH sorts by. 1.7.10 keeps a potion's kind in it, which puts plain potions before upgraded and those
     * before extended; potions newer than that follow the old ones. Splash and lingering potions are items of their own
     * here, so their kind orders them within each.
     */
    static int meta(ItemStack stack) {
        String path = path(stack);
        if (!namespace(stack).equals("minecraft")
                || !(path.equals("potion") || path.equals("splash_potion") || path.equals("lingering_potion"))) {
            return stack.getDamageValue();
        }
        String id = potionId(stack);
        if (id == null || id.indexOf(':') >= 0 && !id.startsWith("minecraft:")) return 0;
        String potion = potion(stack);
        int upgrade = potion.startsWith("strong_") ? 32 : potion.startsWith("long_") ? 64 : 0;
        int number = switch (upgrade == 0 ? potion : potion.substring(potion.indexOf('_') + 1)) {
            case "awkward" -> 16;
            case "thick" -> 32;
            case "mundane" -> 8192;
            case "regeneration" -> 8193;
            case "swiftness" -> 8194;
            case "fire_resistance" -> 8195;
            case "poison" -> 8196;
            case "healing" -> 8197;
            case "night_vision" -> 8198;
            case "weakness" -> 8200;
            case "strength" -> 8201;
            case "slowness" -> 8202;
            case "leaping" -> 8203;
            case "harming" -> 8204;
            case "water_breathing" -> 8205;
            case "invisibility" -> 8206;
            case "slow_falling" -> 8207;
            case "turtle_master" -> 8208;
            case "luck" -> 8209;
            case "wind_charged" -> 8210;
            case "weaving" -> 8211;
            case "oozing" -> 8212;
            case "infested" -> 8213;
            // water, and other mods' potions, which the potion rule then orders by name
            default -> 0;
        };
        return number == 0 ? 0 : number + upgrade;
    }

    /** {@code {number, level}} of every enchantment the stack has (or, for a book, stores), or null without any. */
    public static List<int[]> enchantments(ItemStack stack, ServerLevel level, boolean stored) {
        List<int[]> out = new ArrayList<>();
        //#if 1.20.1
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        ListTag list = tag.getList(stored ? "StoredEnchantments" : "Enchantments", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("id"));
            Enchantment enchantment = id == null ? null : BuiltInRegistries.ENCHANTMENT.get(id);
            out.add(new int[] {enchantment == null ? -1
                    : enchantmentNumber(id.toString(), BuiltInRegistries.ENCHANTMENT.getId(enchantment)), entry.getShort("lvl")});
        }
        //#else
        ItemEnchantments enchantments = stack.getOrDefault(
                stored ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (enchantments.isEmpty()) return null;
        //#endif
        //#if 1.21.1
        Registry<Enchantment> registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        //#elif >=26.1.2
        Registry<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        //#endif
        //#if >=1.21.1
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            Enchantment enchantment = entry.getKey().value();
            out.add(new int[] {enchantmentNumber(String.valueOf(registry.getKey(enchantment)), registry.getId(enchantment)),
                    entry.getIntValue()});
        }
        //#endif
        return out.isEmpty() ? null : out;
    }

    /** The potion's name ("strong_swiftness"), or null. */
    public static String potion(ItemStack stack) {
        String id = potionId(stack);
        return id == null ? null : id.substring(id.indexOf(':') + 1);
    }

    private static String potionId(ItemStack stack) {
        //#if 1.20.1
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("Potion", 8)) return null;
        return tag.getString("Potion");
        //#else
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty()) return null;
        //#endif
        //#if 1.21.1
        return contents.potion().get().unwrapKey().map(key -> key.location().toString()).orElse(null);
        //#elif >=26.1.2
        return contents.potion().get().unwrapKey().map(key -> key.identifier().toString()).orElse(null);
        //#endif
    }

    /** The namespace of the item's id (GTNH's "mod" rule). */
    static String namespace(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    static String path(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    static int registryNumber(ItemStack stack) {
        return BuiltInRegistries.ITEM.getId(stack.getItem());
    }

    private static FoodProperties food(ItemStack stack) {
        //#if 1.20.1
        return stack.getItem().getFoodProperties();
        //#else
        return stack.get(DataComponents.FOOD);
        //#endif
    }

    /** Food points, or Integer.MIN_VALUE for what is not food, so that it comes last. */
    static int hunger(ItemStack stack) {
        FoodProperties food = food(stack);
        //#if 1.20.1
        return food == null ? Integer.MIN_VALUE : food.getNutrition();
        //#else
        return food == null ? Integer.MIN_VALUE : food.nutrition();
        //#endif
    }

    /** GTNH's saturation is the food's saturation modifier; -1 for what is not food, so that it comes last. */
    static float saturation(ItemStack stack) {
        FoodProperties food = food(stack);
        if (food == null) return -1;
        //#if 1.20.1
        return food.getSaturationModifier();
        //#else
        return food.nutrition() > 0 ? food.saturation() / (2 * food.nutrition()) : 0;
        //#endif
    }

    static int burnTime(ItemStack stack, ServerLevel level) {
        //#if <=1.21.1
        int ticks = BogoSorterExtras.platform.burnTime(stack);
        return ticks >= 0 ? ticks : AbstractFurnaceBlockEntity.getFuel().getOrDefault(stack.getItem(), 0);
        //#elif <=26.2
        return level.fuelValues().burnDuration(stack);
        //#else
        // fuel is item data from 26.3 on; with no block in the context it burns as in a plain furnace
        LootContext context = new LootContext.Builder(new LootParams.Builder(level).create(LootContextParamSets.EMPTY))
                .create(Optional.empty());
        return ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
        //#endif
    }
}
