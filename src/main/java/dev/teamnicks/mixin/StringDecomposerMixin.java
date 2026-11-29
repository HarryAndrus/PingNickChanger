package dev.teamnicks.mixin;

import dev.teamnicks.NickReplacer;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Text drawn or measured as a plain String (Font.drawInBatch(String, ...), Font.width(String))
 * is turned into glyphs here. The CosmicSky modpack draws its in-world ping labels this way,
 * so this is what swaps the name above the ping beam (and keeps the label centred).
 * NickReplacer only swaps when ping code is the one drawing.
 */
@Mixin(StringDecomposer.class)
public abstract class StringDecomposerMixin {
    @ModifyVariable(
            method = "iterateFormatted(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true)
    private static String teamnicknames$swapNamesInStrings(String text) {
        return NickReplacer.applyToString(text);
    }
}
