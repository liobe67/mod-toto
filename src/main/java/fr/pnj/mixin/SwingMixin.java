package fr.pnj.mixin;

import fr.pnj.Squad;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class SwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z",
            at = @At("HEAD"), require = 0)
    private void pnj$swing(InteractionHand hand, SwingAnimation animation, boolean self,
                           CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer player) Squad.onPlayerSwing(player, hand);
    }
}
