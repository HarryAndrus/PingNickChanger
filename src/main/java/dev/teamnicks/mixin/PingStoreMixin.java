package dev.teamnicks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Makes CosmicSky modpack pings disappear after 15 seconds instead of 120.
 *
 * PingStore.tick() removes pings older than a fixed 120000 ms, checked inside its removeIf lambda.
 * We swap that constant. require = 0, so a modpack update just leaves the original lifetime.
 */
@Pseudo
@Mixin(targets = "com.example.mymod.modules.pings.PingStore", remap = false)
public abstract class PingStoreMixin {
    private static final long PING_LIFETIME_MS = 15_000L;

    @ModifyConstant(method = {"lambda$tick$0", "lambda$tick$1", "lambda$tick$2"}, remap = false, require = 0,
            constant = @Constant(longValue = 120000L))
    private static long teamnicknames$shorterPingLifetime(long original) {
        return PING_LIFETIME_MS;
    }
}
