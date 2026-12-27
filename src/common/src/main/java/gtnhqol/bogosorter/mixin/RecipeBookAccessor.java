package gtnhqol.bogosorter.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The recipe book's search box, which is not one of the screen's own widgets. */
@Mixin(RecipeBookComponent.class)
public interface RecipeBookAccessor {

    @Accessor("searchBox")
    EditBox bogosorter$searchBox();
}
