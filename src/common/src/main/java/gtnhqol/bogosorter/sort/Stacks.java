package gtnhqol.bogosorter.sort;

import gtnhqol.bogosorter.BogoSorterExtras;
import java.util.ArrayList;
import java.util.List;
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
            out.add(new int[] {enchantment == null ? -1 : BuiltInRegistries.ENCHANTMENT.getId(enchantment), entry.getShort("lvl")});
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
            out.add(new int[] {registry.getId(entry.getKey().value()), entry.getIntValue()});
        }
        //#endif
        return out.isEmpty() ? null : out;
    }

    /** The potion's name ("strong_swiftness"), or null. */
    public static String potion(ItemStack stack) {
        //#if 1.20.1
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("Potion", 8)) return null;
        String id = tag.getString("Potion");
        return id.substring(id.indexOf(':') + 1);
        //#else
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty()) return null;
        //#endif
        //#if 1.21.1
        return contents.potion().get().unwrapKey().map(key -> key.location().getPath()).orElse(null);
        //#elif >=26.1.2
        return contents.potion().get().unwrapKey().map(key -> key.identifier().getPath()).orElse(null);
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
