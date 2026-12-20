package giaction.mixin.client;

import giaction.client.ActionMode;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class DeathInputMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void giaction$pauseOnly(long window,int key,int scan,int action,int mods,CallbackInfo ci) {
        if (key!=GLFW.GLFW_KEY_ESCAPE && action!=GLFW.GLFW_RELEASE && ActionMode.deathLocked()) ci.cancel();
    }
}

@Mixin(Entity.class)
abstract class DeathLookMixin {
    @Inject(method="turn",at=@At("HEAD"),cancellable=true)
    private void giaction$lockView(double x,double y,CallbackInfo ci) {
        if ((Object)this instanceof LocalPlayer && ActionMode.deathLocked()) ci.cancel();
    }
}
