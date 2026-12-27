package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
//#if 1.20.1
import net.minecraft.world.item.enchantment.EnchantmentHelper;
//#endif

/**
 * The usage ticker (GTNH client/usageticker): when the count or damage of a held or worn item changes, it slides in
 * above the hotbar with the total the inventory holds.
 */
public final class Ticker {

    private static final int MAX_TICKS = 60;
    private static final int ANIM_TICKS = 5;
    /**
     * 1.7.10 takes 0.01 texels off each side of an icon's texture (TextureAtlasSprite.initSprite). At GUI scale 3 the
     * ticker can sit half a screen pixel off, where texel edges fall on pixel centres and this decides which texel shows,
     * so the icon is drawn that much larger about its middle.
     */
    private static final float INSET = 16f / 15.98f;

    /**
     * The position in this list places the element. GTNH's four armour elements read 1.7.10's armour slots 0 to 3, which
     * run from the boots up, so armour shows as helmet, chestplate, leggings, boots from left to right.
     */
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET,
            EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private static final ItemStack[] last = new ItemStack[SLOTS.length];
    private static final int[] lastCount = new int[SLOTS.length];
    private static final int[] showTicks = new int[SLOTS.length];

    private Ticker() {
    }

    static void reset() {
        for (int i = 0; i < SLOTS.length; i++) {
            last[i] = null;
            lastCount[i] = 0;
            showTicks[i] = 0;
        }
    }

    private static boolean enabled(int element) {
        if (!Config.tickerEnabled) return false;
        if (element == 0) return Config.tickerMainHand;
        if (element == 1) return Config.tickerOffHand;
        return Config.tickerArmor;
    }

    static void tick(Player player) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (!enabled(i)) {
                showTicks[i] = 0;
                last[i] = null;
                continue;
            }
            ItemStack stack = player.getItemBySlot(SLOTS[i]);
            int count = count(player, stack);
            ItemStack shown = displayed(player, i, stack, count);
            if (shown == null) {
                showTicks[i] = 0;
            } else if (changed(shown, last[i], count, lastCount[i])) {
                boolean done = showTicks[i] == 0;
                boolean animatingIn = showTicks[i] > MAX_TICKS - ANIM_TICKS;
                boolean animatingOut = showTicks[i] < ANIM_TICKS && !done;
                if (animatingOut) showTicks[i] = MAX_TICKS - showTicks[i];
                else if (!animatingIn) showTicks[i] = done ? MAX_TICKS : MAX_TICKS - ANIM_TICKS;
            } else if (showTicks[i] > 0) {
                showTicks[i]--;
            }
            last[i] = shown == null ? null : shown.copy();
            lastCount[i] = count;
        }
    }

    private static boolean changed(ItemStack now, ItemStack before, int count, int countBefore) {
        return before == null || before.getItem() != now.getItem() || before.getDamageValue() != now.getDamageValue()
                || count != countBefore;
    }

    /** What an element shows for the stack in its slot: the stack, the arrows of a bow, or nothing. */
    private static ItemStack displayed(Player player, int element, ItemStack stack, int count) {
        if (stack.isEmpty()) return null;
        if (Config.tickerArrows && isBow(stack)) return count > 0 ? ammo(player, stack) : null;
        if (element <= 1 && !stack.isStackable()) return null;
        if (count == stack.getCount()) return null;
        return stack;
    }

    /** How many of this item the inventory and off hand hold; for a bow, the arrows it could shoot. */
    private static int count(Player player, ItemStack stack) {
        if (stack.isEmpty()) return 0;
        boolean bow = Config.tickerArrows && isBow(stack);
        ItemStack wanted = bow ? ammo(player, stack) : stack;
        if (wanted == null) return 0;
        int total = 0;
        for (int i = 0; i <= 36; i++) {
            ItemStack other = held(player, i);
            if (!other.isEmpty() && (same(other, wanted) || bow && other.getItem() == Items.ARROW)) total += other.getCount();
        }
        return total;
    }

    /** The 36 inventory slots and then the off hand: GTNH's main inventory, which holds Backhand's off hand. */
    private static ItemStack held(Player player, int i) {
        return i < 36 ? player.getInventory().getItem(i) : player.getItemBySlot(EquipmentSlot.OFFHAND);
    }

    private static boolean same(ItemStack a, ItemStack b) {
        //#if 1.20.1
        return ItemStack.isSameItemSameTags(a, b);
        //#else
        return ItemStack.isSameItemSameComponents(a, b);
        //#endif
    }

    private static boolean isBow(ItemStack stack) {
        return Config.bowItems.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** The first listed arrow in the inventory, else a plain arrow; with Infinity, only a listed one. */
    private static ItemStack ammo(Player player, ItemStack bow) {
        for (String id : Config.arrowItems) {
            for (int i = 0; i <= 36; i++) {
                ItemStack other = held(player, i);
                if (!other.isEmpty() && BuiltInRegistries.ITEM.getKey(other.getItem()).toString().equals(id)) return other;
            }
        }
        return infinity(bow) ? null : new ItemStack(Items.ARROW);
    }

    private static boolean infinity(ItemStack bow) {
        //#if 1.20.1
        return EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, bow) > 0;
        //#else
        return bow.getEnchantments().keySet().stream().anyMatch(e -> e.is(Enchantments.INFINITY));
        //#endif
    }

    /** Drawn with the hotbar, so F1 hides it. */
    //#if <=1.21.1
    public static void render(GuiGraphics g, float partial) {
    //#else
    public static void render(GuiGraphicsExtractor g, float partial) {
    //#endif
        Player player = Minecraft.getInstance().player;
        if (player == null || !Config.tickerEnabled) return;
        for (int i = 0; i < SLOTS.length; i++) {
            if (showTicks[i] <= 0 || !enabled(i)) continue;
            ItemStack stack = player.getItemBySlot(SLOTS[i]);
            int count = count(player, stack);
            ItemStack shown = displayed(player, i, stack, count);
            if (shown == null) continue;
            count = count(player, shown);

            float progress = showTicks[i] < ANIM_TICKS ? Math.max(0, showTicks[i] - partial) / ANIM_TICKS
                    : Math.min(ANIM_TICKS, MAX_TICKS - showTicks[i] + partial) / ANIM_TICKS;
            float anim = -progress * (progress - 2) * 19f;

            int slots = i >= 2 ? 4 : Config.tickerOffHand ? 2 : 1;
            int index = slots - i - 1;
            float x = g.guiWidth() / 2f - 30 - (190 / 2f - index * 22) - slots * 20;
            float y = g.guiHeight() - anim;

            // A worn piece is not part of the inventory total: it is drawn alone, with no number
            ItemStack drawn = shown.copy();
            drawn.setCount(Math.max(1, count));
            String text = count > 1 ? slim(count) : null;
            Font font = Minecraft.getInstance().font;
            //#if <=1.21.1
            g.pose().pushPose();
            g.pose().translate(x, y, 0f);
            g.pose().pushPose();
            g.pose().translate(8f, 8f, 0f);
            g.pose().scale(INSET, INSET, 1f);
            g.pose().translate(-8f, -8f, 0f);
            g.renderItem(drawn, 0, 0);
            g.pose().popPose();
            // the height vanilla draws the count at, above the item
            g.pose().pushPose();
            g.pose().translate(0f, 0f, 200f);
            if (text != null && SmoothText.draw(g, font, text, 19 - 2 - font.width(text), 6 + 3, -1, true)) text = "";
            g.pose().popPose();
            g.renderItemDecorations(font, drawn, 0, 0, text);
            g.pose().popPose();
            //#else
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().pushMatrix();
            g.pose().translate(8f, 8f);
            g.pose().scale(INSET, INSET);
            g.pose().translate(-8f, -8f);
            g.item(drawn, 0, 0);
            g.pose().popMatrix();
            if (text != null && SmoothText.draw(g, font, text, 19 - 2 - font.width(text), 6 + 3, -1, true)) text = "";
            g.itemDecorations(font, drawn, 0, 0, text);
            g.pose().popMatrix();
            //#endif
        }
    }

    /** At most three characters: 999, 1.2K, 12K (GTNH ReadableNumberConverter). */
    static String slim(long number) {
        String plain = Long.toString(number);
        if (plain.length() <= 3) return plain;
        long base = number;
        long last = base * 1000;
        int exponent = -1;
        int size = plain.length();
        while (size > 3) {
            last = base;
            base /= 1000;
            exponent++;
            size = Long.toString(base).length() + 1;
        }
        char suffix = "KMGTPE".charAt(exponent);
        DecimalFormat format = new DecimalFormat(".#;0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.DOWN);
        String precise = format.format(last / 1000.0) + suffix;
        return precise.length() <= 3 ? precise : base + "" + suffix;
    }
}
