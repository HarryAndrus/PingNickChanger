package dev.teamnicks.mixin;

import com.example.mymod.modules.pings.Ping;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.teamnicks.PingColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Colours each ping's beam and ground box by who sent it (built-in list in PingColors).
 *
 * The CosmicSky modpack reads one colour from its config and draws every ping with it. For each ping it
 * calls Ping.world() first, then drawBeam and drawMarker with that colour as r, g, b floats. We note the
 * ping's owner at the world() call and swap the colour on the two draw calls.
 *
 * Targets use intermediary names because remap is off (the modpack is not in the mappings).
 * Everything is require = 0, so if a modpack update changes this code, beams just stay the default colour.
 */
@Pseudo
@Mixin(targets = "com.example.mymod.modules.pings.PingBeamRenderer", remap = false)
public abstract class PingBeamRendererMixin {
    @Shadow(remap = false)
    private static void drawBeam(VertexConsumer buffer, PoseStack.Pose pose, float height, float r, float g, float b) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private static void drawMarker(VertexConsumer buffer, PoseStack.Pose pose, float r, float g, float b) {
        throw new AssertionError();
    }

    @Redirect(method = "render", remap = false, require = 0,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/example/mymod/modules/pings/Ping;world()Ljava/lang/String;"))
    private static String teamnicknames$notePingOwner(Ping ping) {
        try {
            PingColors.setCurrentPlayer(ping.player());
        } catch (Throwable t) {
            PingColors.setCurrentPlayer(null);
        }
        return ping.world();
    }

    @Redirect(method = "render", remap = false, require = 0,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/example/mymod/modules/pings/PingBeamRenderer;drawBeam(Lnet/minecraft/class_4588;Lnet/minecraft/class_4587$class_4665;FFFF)V"))
    private static void teamnicknames$colourBeam(VertexConsumer buffer, PoseStack.Pose pose, float height, float r, float g, float b) {
        Integer c = PingColors.current();
        if (c != null) {
            r = ((c >> 16) & 0xFF) / 255f;
            g = ((c >> 8) & 0xFF) / 255f;
            b = (c & 0xFF) / 255f;
        }
        drawBeam(buffer, pose, height, r, g, b);
    }

    @Redirect(method = "render", remap = false, require = 0,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/example/mymod/modules/pings/PingBeamRenderer;drawMarker(Lnet/minecraft/class_4588;Lnet/minecraft/class_4587$class_4665;FFF)V"))
    private static void teamnicknames$colourMarker(VertexConsumer buffer, PoseStack.Pose pose, float r, float g, float b) {
        Integer c = PingColors.current();
        if (c != null) {
            r = ((c >> 16) & 0xFF) / 255f;
            g = ((c >> 8) & 0xFF) / 255f;
            b = (c & 0xFF) / 255f;
        }
        drawMarker(buffer, pose, r, g, b);
    }
}
