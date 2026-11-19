package dev.teamnicks.mixin;

import dev.teamnicks.NickReplacer;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Measure text with the nickname too, so centred nametags and tab-list columns
 * are sized for what is actually drawn.
 */
@Mixin(StringSplitter.class)
public abstract class StringSplitterMixin {
    @ModifyVariable(
            method = "stringWidth(Lnet/minecraft/network/chat/FormattedText;)F",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText teamnicknames$swapNamesForWidth(FormattedText text) {
        return NickReplacer.apply(text);
    }
}
