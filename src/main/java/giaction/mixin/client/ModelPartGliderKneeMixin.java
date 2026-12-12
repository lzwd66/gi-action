package giaction.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.client.GliderKnee;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ModelPart.class)
abstract class ModelPartGliderKneeMixin implements GliderKnee.Part {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Unique private GliderKnee giaction$kneeMesh;
    @Unique private float giaction$bend;

    @Override
    public void giaction$setKneeBend(float angle) {
        giaction$bend = angle;
    }

    @Override
    public float giaction$kneeBend() {
        return giaction$bend;
    }

    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void giaction$copyKneeBend(ModelPart source, CallbackInfo callback) {
        giaction$bend = ((GliderKnee.Part) (Object) source).giaction$kneeBend();
    }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void giaction$drawBentLeg(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay,
                                    float red, float green, float blue, float alpha, CallbackInfo callback) {
        if (Math.abs(giaction$bend) < 0.001F) {
            return;
        }
        if (giaction$kneeMesh == null) {
            giaction$kneeMesh = new GliderKnee(cubes);
        }
        giaction$kneeMesh.render(pose, buffer, light, overlay, red, green, blue, alpha, giaction$bend);
        callback.cancel();
    }
}
