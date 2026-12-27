package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.platform.NativeImage;
import gtnhqol.bogosorter.mixin.SpriteContentsAccessor;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
//#if >1.21.1
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
//#endif

/**
 * The hue of an item's main texture (0 to 359, grey 0, 361 when it cannot be read), for the color sort rule. GTNH's
 * ItemColorHelper never reads a texture and gives every item the same hue; here the rule does what its name says.
 */
final class ItemColor {

    private static final Map<TextureAtlasSprite, Integer> HUES = new HashMap<>();

    private ItemColor() {
    }

    static int hue(ItemStack stack) {
        try {
            TextureAtlasSprite sprite = sprite(stack);
            if (sprite == null) return 361;
            return HUES.computeIfAbsent(sprite, ItemColor::average);
        } catch (RuntimeException | LinkageError e) {
            return 361;
        }
    }

    static void reset() {
        HUES.clear();
    }

    private static TextureAtlasSprite sprite(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        //#if <=1.21.1
        return mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0).getParticleIcon();
        //#else
        ItemStackRenderState state = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, mc.level, null, 0);
        Material.Baked material = state.pickParticleMaterial(RandomSource.create(0));
        return material == null ? null : material.sprite();
        //#endif
    }

    private static int average(TextureAtlasSprite sprite) {
        NativeImage image = ((SpriteContentsAccessor) sprite.contents()).bogosorter$image();
        long red = 0;
        long green = 0;
        long blue = 0;
        long count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                //#if <=1.21.1
                int abgr = image.getPixelRGBA(x, y);
                int argb = abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | (abgr >> 16 & 0xFF);
                //#else
                int argb = image.getPixel(x, y);
                //#endif
                if (argb >>> 24 == 0) continue;
                red += argb >> 16 & 0xFF;
                green += argb >> 8 & 0xFF;
                blue += argb & 0xFF;
                count++;
            }
        }
        return count == 0 ? 0 : hue((int) (red / count), (int) (green / count), (int) (blue / count));
    }

    /** GTNH's getHue. */
    private static int hue(int red, int green, int blue) {
        float r = red / 255f;
        float g = green / 255f;
        float b = blue / 255f;
        if (r == g && r == b) return 0;
        float min = Math.min(r, Math.min(g, b));
        float hue;
        if (r >= g && r >= b) {
            hue = ((g - b) / (r - min)) % 6;
        } else if (g >= r && g >= b) {
            hue = ((b - r) / (g - min)) + 2;
        } else {
            hue = ((r - g) / (b - min)) + 4;
        }
        hue *= 60;
        if (hue < 0) hue += 360;
        return (int) hue;
    }
}
