package gtnhqol.bogosorter.sort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The order a sort puts piles in: the player's item rules, each ascending or inverted, then registry order, then damage
 * (GTNH common/sort/SortHandler and ItemCompareHelper).
 */
public final class SortOrder {

    /** What the client told about a slot, for the rules only it can answer. */
    public record ClientData(String name, int hue) {
    }

    /** One pile: a stack with the merged count, and the client's data of the first slot it came from. */
    public static final class Pile {

        public final ItemStack stack;
        final ClientData client;

        public Pile(ItemStack stack, ClientData client) {
            this.stack = stack;
            this.client = client;
        }
    }

    private static final Pattern SLAB = Pattern.compile(".*Slab([A-Z].*)?");
    private static final Pattern STAIR = Pattern.compile(".*Stairs?([A-Z].*)?");
    private static final Pattern PIPE = Pattern.compile(".*(Pipe|Cable|Wire)([A-Z].*)?");

    private final List<SortConfig.Ordered<ItemRule>> items;
    private final List<SortConfig.Ordered<NbtRule>> nbts;
    private final ServerLevel level;

    public SortOrder(List<SortConfig.Ordered<ItemRule>> items, List<SortConfig.Ordered<NbtRule>> nbts, ServerLevel level) {
        this.items = items;
        this.nbts = nbts;
        this.level = level;
    }

    public Comparator<Pile> comparator() {
        return (a, b) -> {
            for (SortConfig.Ordered<ItemRule> entry : items) {
                int result = compare(entry.rule(), a, b);
                if (result != 0) return entry.inverted() ? -result : result;
            }
            int result = Integer.compare(Stacks.registryNumber(a.stack), Stacks.registryNumber(b.stack));
            return result != 0 ? result : Integer.compare(a.stack.getDamageValue(), b.stack.getDamageValue());
        };
    }

    private int compare(ItemRule rule, Pile a, Pile b) {
        ItemStack x = a.stack;
        ItemStack y = b.stack;
        return switch (rule) {
            case MOD -> Stacks.namespace(x).compareTo(Stacks.namespace(y));
            case ID -> Stacks.path(x).compareTo(Stacks.path(y));
            case META -> Integer.compare(x.getDamageValue(), y.getDamageValue());
            case REGISTRY_ORDER -> Integer.compare(Stacks.registryNumber(x), Stacks.registryNumber(y));
            case DISPLAY_NAME -> name(a).compareTo(name(b));
            case NBT_SIZE -> withData(x, y, SortOrder::size);
            case NBT_HAS -> has(Stacks.data(x, level), Stacks.data(y, level));
            case NBT_RULES -> {
                int result = has(Stacks.data(x, level), Stacks.data(y, level));
                yield result != 0 || Stacks.data(x, level) == null ? result : nbtRules(x, y);
            }
            case NBT_ALL_VALUES -> withData(x, y, SortOrder::allValues);
            case COUNT -> Integer.compare(y.getCount(), x.getCount());
            // GTNH never fills its ore dictionary names, materials and prefixes, so these three do nothing there
            case ORE_DICT, MATERIAL, ORE_PREFIX -> 0;
            case BURN_TIME -> Integer.compare(Stacks.burnTime(y, level), Stacks.burnTime(x, level));
            case BLOCK_TYPE -> blockType(x, y);
            case HUNGER -> Integer.compare(Stacks.hunger(y), Stacks.hunger(x));
            case SATURATION -> Float.compare(Stacks.saturation(y), Stacks.saturation(x));
            case COLOR -> Integer.compare(hue(a), hue(b));
        };
    }

    private static String name(Pile pile) {
        String name = pile.client != null && !pile.client.name().isEmpty() ? pile.client.name() : pile.stack.getHoverName().getString();
        return ChatFormatting.stripFormatting(name);
    }

    private static int hue(Pile pile) {
        return pile.client != null ? pile.client.hue() : 361;
    }

    /** Without data before with. */
    private static int has(CompoundTag a, CompoundTag b) {
        if ((a == null) == (b == null)) return 0;
        return a == null ? -1 : 1;
    }

    private int withData(ItemStack x, ItemStack y, java.util.Comparator<CompoundTag> compare) {
        CompoundTag a = Stacks.data(x, level);
        CompoundTag b = Stacks.data(y, level);
        int result = has(a, b);
        return result != 0 || a == null ? result : compare.compare(a, b);
    }

    // The NBT rules

    private int nbtRules(ItemStack x, ItemStack y) {
        for (SortConfig.Ordered<NbtRule> entry : nbts) {
            int result = switch (entry.rule()) {
                case POTION -> nullable(Stacks.potion(x), Stacks.potion(y), SortOrder::potion);
                case ENCHANTMENT -> nullable(Stacks.enchantments(x, level, false), Stacks.enchantments(y, level, false),
                        SortOrder::enchantments);
                case ENCHANTMENT_BOOK -> nullable(Stacks.enchantments(x, level, true), Stacks.enchantments(y, level, true),
                        SortOrder::enchantments);
            };
            if (result != 0) return entry.inverted() ? -result : result;
        }
        return 0;
    }

    private static <T> int nullable(T a, T b, java.util.Comparator<T> compare) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        return compare.compare(a, b);
    }

    /** By the potion without its strong_ or long_, then normal, long, strong. */
    static int potion(String a, String b) {
        int result = plain(a).compareTo(plain(b));
        if (result != 0) return result;
        boolean strongA = a.startsWith("strong");
        if (strongA != b.startsWith("strong")) return strongA ? 1 : -1;
        return Boolean.compare(a.startsWith("long"), b.startsWith("long"));
    }

    private static String plain(String potion) {
        return potion.startsWith("strong") || potion.startsWith("long") ? potion.substring(potion.indexOf('_') + 1) : potion;
    }

    /** By the sum of the enchantment numbers, then the sum of the levels. */
    private static int enchantments(List<int[]> a, List<int[]> b) {
        for (int part = 0; part < 2; part++) {
            int result = Integer.compare(sum(a, part), sum(b, part));
            if (result != 0) return result;
        }
        return 0;
    }

    private static int sum(List<int[]> list, int part) {
        int total = 0;
        for (int[] entry : list) total += entry[part];
        return total;
    }

    // Data as a tree

    private static Iterable<String> keys(CompoundTag tag) {
        //#if <=1.21.1
        return tag.getAllKeys();
        //#else
        return tag.keySet();
        //#endif
    }

    /** More entries later: at the top, then over all compounds one level down, and so on. */
    private static int size(CompoundTag a, CompoundTag b) {
        List<CompoundTag> left = List.of(a);
        List<CompoundTag> right = List.of(b);
        while (true) {
            int result = Integer.compare(entries(left), entries(right));
            if (result != 0) return result;
            if (left.isEmpty() && right.isEmpty()) return 0;
            left = children(left);
            right = children(right);
        }
    }

    private static int entries(List<CompoundTag> tags) {
        int total = 0;
        for (CompoundTag tag : tags) total += tag.size();
        return total;
    }

    private static List<CompoundTag> children(List<CompoundTag> tags) {
        List<CompoundTag> out = new ArrayList<>();
        for (CompoundTag tag : tags) {
            for (String key : keys(tag)) {
                if (tag.get(key) instanceof CompoundTag child) out.add(child);
            }
        }
        return out;
    }

    /** Every key both have, their comparisons summed and clamped. */
    private static int allValues(CompoundTag a, CompoundTag b) {
        int total = 0;
        for (String key : keys(a)) {
            if (b.contains(key)) total += value(a.get(key), b.get(key));
        }
        return Math.max(-1, Math.min(1, total));
    }

    private static int value(Tag a, Tag b) {
        if (a.getId() != b.getId()) return 0;
        if (a instanceof CompoundTag compound) return allValues(compound, (CompoundTag) b);
        if (a instanceof NumericTag number) {
            //#if <=1.21.1
            return Double.compare(number.getAsDouble(), ((NumericTag) b).getAsDouble());
            //#else
            return Double.compare(number.doubleValue(), ((NumericTag) b).doubleValue());
            //#endif
        }
        if (a.getId() == Tag.TAG_STRING) {
            //#if <=1.21.1
            return a.getAsString().compareTo(b.getAsString());
            //#else
            return a.asString().orElse("").compareTo(b.asString().orElse(""));
            //#endif
        }
        if (a instanceof ListTag list) {
            ListTag other = (ListTag) b;
            int result = Integer.compare(list.size(), other.size());
            if (result != 0) return result;
            int total = 0;
            for (int i = 0; i < list.size(); i++) total += value(compound(list, i), compound(other, i));
            return total;
        }
        if (a instanceof ByteArrayTag bytes) {
            byte[] left = bytes.getAsByteArray();
            byte[] right = ((ByteArrayTag) b).getAsByteArray();
            if (left.length != right.length) return left.length < right.length ? -1 : 1;
            int total = 0;
            for (int i = 0; i < left.length; i++) total += Byte.compare(left[i], right[i]);
            return total;
        }
        if (a instanceof IntArrayTag ints) {
            int[] left = ints.getAsIntArray();
            int[] right = ((IntArrayTag) b).getAsIntArray();
            if (left.length != right.length) return left.length < right.length ? -1 : 1;
            int total = 0;
            for (int i = 0; i < left.length; i++) total += Integer.compare(left[i], right[i]);
            return total;
        }
        return 0;
    }

    /** GTNH reads list elements as compounds: anything else reads as an empty one. */
    private static CompoundTag compound(ListTag list, int index) {
        //#if <=1.21.1
        return list.getCompound(index);
        //#else
        return list.getCompoundOrEmpty(index);
        //#endif
    }

    // Blocks

    /**
     * GTNH counts 1.7.10's ItemBlock and ItemReed: doors, beds, signs, heads, redstone dust, seeds and crops had item
     * classes of their own there.
     */
    private static boolean isBlock(Item item) {
        if (!(item instanceof BlockItem blockItem)) return false;
        Block block = blockItem.getBlock();
        return !(block instanceof DoorBlock || block instanceof BedBlock || block instanceof SignBlock
                || block instanceof AbstractSkullBlock || block == Blocks.REDSTONE_WIRE || block instanceof CropBlock
                || block instanceof StemBlock || block instanceof NetherWartBlock || block instanceof CocoaBlock
                || block instanceof SweetBerryBushBlock || block instanceof CaveVinesBlock
                || block instanceof PitcherCropBlock || block instanceof PowderSnowBlock);
    }

    private static int blockType(ItemStack x, ItemStack y) {
        boolean a = isBlock(x.getItem());
        boolean b = isBlock(y.getItem());
        int result = Boolean.compare(b, a);
        if (result != 0 || !a) return result;
        Block left = ((BlockItem) x.getItem()).getBlock();
        Block right = ((BlockItem) y.getItem()).getBlock();
        List<Function<Block, Boolean>> first = List.of(block -> solid(block.defaultBlockState()),
                block -> block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                block -> block.defaultBlockState().canOcclude(),
                block -> block instanceof SlabBlock || SLAB.matcher(block.getClass().getSimpleName()).matches(),
                block -> block instanceof StairBlock || STAIR.matcher(block.getClass().getSimpleName()).matches(),
                //#if <=1.21.1
                // vanilla's own wires by type as well: Fabric renames its classes on these versions
                block -> block instanceof net.minecraft.world.level.block.RedStoneWireBlock
                        || block instanceof net.minecraft.world.level.block.TripWireBlock
                        || block instanceof net.minecraft.world.level.block.TripWireHookBlock
                        || PIPE.matcher(block.getClass().getSimpleName()).matches());
                //#else
                block -> PIPE.matcher(block.getClass().getSimpleName()).matches());
                //#endif
        for (Function<Block, Boolean> property : first) {
            result = Boolean.compare(property.apply(right), property.apply(left));
            if (result != 0) return result;
        }
        return Boolean.compare(left.defaultBlockState().hasBlockEntity(), right.defaultBlockState().hasBlockEntity());
    }

    private static boolean solid(BlockState state) {
        //#if <=1.21.1
        return state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        //#else
        return state.isSolidRender();
        //#endif
    }
}
