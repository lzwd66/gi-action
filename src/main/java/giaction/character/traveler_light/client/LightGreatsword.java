package giaction.character.traveler_light.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.character.traveler_light.TravelerCast;
import giaction.client.CommonPlayerMotion;
import giaction.client.CommonPlayerRig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** A faceted light blade extending from the animated wrist along the forearm. */
public final class LightGreatsword {
    private LightGreatsword() {}

    public static boolean draw(AbstractClientPlayer player, PlayerModel<?> model, PoseStack pose,
                               MultiBufferSource buffers, float frame) {
        var motion=CommonPlayerMotion.get(player);
        if (motion==null || motion.cast()==TravelerCast.NONE || !CommonPlayerRig.animates(player)) return false;
        if (motion.cast()!=TravelerCast.SLASH || player.isInvisible()) return true;
        float t=motion.castTime(frame);
        float grow=Mth.clamp((t-22)/13,0,1), fade=Mth.clamp((48-t)/5,0,1);
        if (grow<=0 || fade<=0) return true;
        boolean left=motion.leftHanded();
        pose.pushPose();
        (left ? model.leftArm : model.rightArm).translateAndRotate(pose);
        pose.translate((left ? 1 : -1)*("slim".equals(player.getModelName()) ? .5 : 1)/16,.56,0);
        float length=(.35f+2.45f*grow*grow+.85f*Mth.clamp((t-36)/4,0,1))*fade;
        pose.scale(grow*fade,length,grow*fade);
        var matrix=pose.last().pose();
        var mesh=buffers.getBuffer(RenderType.lightning());
        for (int i=0;i<4;i++) {
            float a=i*Mth.HALF_PI, b=a+Mth.HALF_PI;
            int tint=i%2==0 ? 0x96EDFF : 0xFFCCE9;
            for (int j=0;j<2;j++) {
                float w=j==0 ? .19f : .11f;
                int color=j==0 ? tint : 0xFFFFF0;
                int alpha=j==0 ? 95 : 238;
                point(mesh,matrix,0,0,0,color,alpha);
                point(mesh,matrix,Mth.cos(a)*w,.16f,Mth.sin(a)*w,color,alpha);
                point(mesh,matrix,0,1,0,color,alpha);
                point(mesh,matrix,Mth.cos(b)*w,.16f,Mth.sin(b)*w,color,alpha);
            }
            point(mesh,matrix,0,.045f,0,0xFFFFFF,225);
            point(mesh,matrix,Mth.cos(a)*.48f,.16f,Mth.sin(a)*.48f,tint,124);
            point(mesh,matrix,0,.215f,0,0xFFFFFF,225);
            point(mesh,matrix,Mth.cos(b)*.04f,.12f,Mth.sin(b)*.04f,tint,140);
        }
        pose.popPose();
        return true;
    }

    private static void point(VertexConsumer out, Matrix4f m, float x, float y, float z, int color, int alpha) {
        out.vertex(m,x,y,z).color(color>>16&255,color>>8&255,color&255,alpha).endVertex();
    }
}
