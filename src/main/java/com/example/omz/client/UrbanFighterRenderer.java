package com.example.omz.client;

import com.example.omz.OmzMod;
import com.example.omz.anim.OmzModel;
import com.example.omz.entity.UrbanFighterEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;

/**
 * Draws a CPU-skinned mesh. The model is loaded once from
 * assets/omz/models/entity/urban_character.omzmodel and shared by all entities of this type.
 *
 * Because Minecraft's entity render types work with quads, every triangle is emitted as a
 * degenerate quad (v0, v1, v2, v2).
 */
public class UrbanFighterRenderer extends EntityRenderer<UrbanFighterEntity> {

    public static final ResourceLocation TEXTURE =
            new ResourceLocation(OmzMod.MODID, "textures/entity/urban_character.png");
    private static final ResourceLocation MODEL_FILE =
            new ResourceLocation(OmzMod.MODID, "models/entity/urban_character.omzmodel");

    /** Visual scale: the model is 1.66 m tall; 1.0 keeps it at ~1.66 blocks (about Steve's height). */
    private static final float SCALE = 1.0F;

    private static OmzModel model;
    private static boolean loadFailed;

    // Scratch buffers (the render thread is single-threaded, so sharing is fine).
    private static float[] pose, tmpPose, skinMat, outPos, outNrm;

    public UrbanFighterRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.4F;
    }

    /** Called on resource reload (F3+T) so the model is re-read. */
    public static void invalidate() {
        model = null;
        loadFailed = false;
    }

    private static OmzModel getModel() {
        if (model == null && !loadFailed) {
            try (InputStream in = Minecraft.getInstance().getResourceManager()
                    .getResource(MODEL_FILE).orElseThrow().open()) {
                OmzModel m = OmzModel.load(in);
                pose = new float[m.poseSize()];
                tmpPose = new float[m.poseSize()];
                skinMat = new float[m.boneCount * 12];
                outPos = new float[m.vertexCount * 3];
                outNrm = new float[m.vertexCount * 3];
                model = m;
            } catch (IOException | RuntimeException e) {
                loadFailed = true;
                OmzMod.LOGGER.error("Could not load {}", MODEL_FILE, e);
            }
        }
        return model;
    }

    @Override
    public ResourceLocation getTextureLocation(UrbanFighterEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(UrbanFighterEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        OmzModel m = getModel();
        if (m != null) {
            entity.animator.buildPose(m, partialTick, pose, tmpPose);
            m.skin(pose, skinMat, outPos, outNrm);

            poseStack.pushPose();

            // The converted model faces +Z. A Minecraft entity with yaw 0 also faces +Z (south),
            // and increasing yaw turns it clockwise seen from above, hence the minus sign.
            float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));

            if (entity.deathTime > 0) {
                float f = ((float) entity.deathTime + partialTick - 1.0F) / 20.0F * 1.6F;
                f = Math.min(Mth.sqrt(f), 1.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(f * 90.0F));
            }
            poseStack.scale(SCALE, SCALE, SCALE);

            PoseStack.Pose last = poseStack.last();
            Matrix4f mat = last.pose();
            Matrix3f nmat = last.normal();
            int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));

            final int[] idx = m.indices;
            final float[] uv = m.uv;
            for (int i = 0; i < idx.length; i += 3) {
                int a = idx[i], b = idx[i + 1], c = idx[i + 2];
                put(vc, mat, nmat, a, uv, overlay, packedLight);
                put(vc, mat, nmat, b, uv, overlay, packedLight);
                put(vc, mat, nmat, c, uv, overlay, packedLight);
                put(vc, mat, nmat, c, uv, overlay, packedLight);   // degenerate 4th vertex -> quad
            }
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);   // name tag
    }

    private static void put(VertexConsumer vc, Matrix4f mat, Matrix3f nmat, int v,
                            float[] uv, int overlay, int light) {
        vc.vertex(mat, outPos[v * 3], outPos[v * 3 + 1], outPos[v * 3 + 2])
          .color(255, 255, 255, 255)
          .uv(uv[v * 2], uv[v * 2 + 1])
          .overlayCoords(overlay)
          .uv2(light)
          .normal(nmat, outNrm[v * 3], outNrm[v * 3 + 1], outNrm[v * 3 + 2])
          .endVertex();
    }
}
