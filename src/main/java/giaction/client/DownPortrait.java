package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import giaction.GIAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

@Mod.EventBusSubscriber(modid=GIAction.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class DownPortrait {
    private static ShaderInstance gray;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        var id=ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,"down_portrait");
        event.registerShader(new ShaderInstance(event.getResourceProvider(),id,DefaultVertexFormat.POSITION_TEX),
                shader -> gray=shader);
    }

    // Sample the face and hat from the current skin, including downloaded player skins.
    static void draw(GuiGraphics graphics,ResourceLocation skin,int x,int y,int size) {
        graphics.flush();
        var previous=RenderSystem.getShader();
        RenderSystem.setShader(() -> gray);
        RenderSystem.setShaderTexture(0,skin);
        try {
            var m=graphics.pose().last().pose();
            var mesh=Tesselator.getInstance().getBuilder();
            mesh.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            mesh.vertex(m,x,y,0).uv(.125f,.125f).endVertex();
            mesh.vertex(m,x,y+size,0).uv(.125f,.25f).endVertex();
            mesh.vertex(m,x+size,y+size,0).uv(.25f,.25f).endVertex();
            mesh.vertex(m,x+size,y,0).uv(.25f,.125f).endVertex();
            BufferUploader.drawWithShader(mesh.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
    }
}
