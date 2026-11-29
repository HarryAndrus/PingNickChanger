package dev.teamnicks.mixin;

import dev.teamnicks.NickReplacer;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The chat box turns each message into wrapped lines here, once, when the message arrives
 * (and again when the chat is resized). Swapping the whole message here, rather than line by
 * line, lets us decide "is this a ping message?" and also wraps the lines at the nickname's width.
 * The message itself, which other mods such as CosmicPings read, is not changed.
 */
@Mixin(ComponentRenderUtils.class)
public abstract class ComponentRenderUtilsMixin {
    @ModifyVariable(method = "wrapComponents", at = @At("HEAD"), argsOnly = true)
    private static FormattedText teamnicknames$swapPingMessages(FormattedText text) {
        return NickReplacer.applyToChatMessage(text);
    }
}
