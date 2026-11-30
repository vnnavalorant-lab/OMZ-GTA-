package com.example.omz.client;

import com.example.omz.OmzMod;
import com.example.omz.anim.OmzModel;
import com.example.omz.entity.OmzFighterEntity;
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
 * Draws a CPU-skinned mesh. Each renderer instance (one per entity type) loads its own
 * .omzmodel from assets/omz/models/entity/ and shares it between all entities of that type.
 *
 * Because Minecraft's entity render types work with quads, every triangle is emitted as a
 * degenerate quad (v0, v1, v2, v2).
 */
public class OmzFighterRenderer<T extends OmzFighterEntity> extends EntityRenderer<T> {

    private final ResourceLocation texture;
    private final ResourceLocation modelFile;

    /** The model is ~1.66 m tall at scale 1.0; the real size comes from OmzFighterEntity.SCALE. */
    private static final float SCALE = OmzFighterEntity.SCALE;

    /** Bumped on resource reload (F3+T) so every renderer re-reads its model. */
    private static int reloadGeneration = 0;

    private OmzModel model;
    private boolean loadFailed;
    private int loadedGeneration = -1;

    // Scratch buffers (the render thread is single-threaded; one set per renderer instance).
    private float[] pose, tmpPose, skinMat, outPos, outNrm;
    /** Pose-stack transforms in the row-major layout OmzModel.skin expects. */
    private final float[] xf = new float[12], nxf = new float[9];

    /**
     * @param texture   e.g. new ResourceLocation(MODID, "textures/entity/christal.png")
     * @param modelFile e.g. new ResourceLocation(MODID, "models/entity/christal.omzmodel")
     */
    public OmzFighterRenderer(EntityRendererProvider.Context context, ResourceLocation texture, ResourceLocation modelFile) {
        super(context);
        this.shadowRadius = 0.4F * OmzFighterEntity.SCALE;
        this.texture = texture;
        this.modelFile = modelFile;
    }

    public static void invalidate() {
        reloadGeneration++;
    }

    private OmzModel getModel() {
        if (loadedGeneration != reloadGeneration) {
            loadedGeneration = reloadGeneration;
            model = null;
            loadFailed = false;
        }
        if (model == null && !loadFailed) {
            try (InputStream in = Minecraft.getInstance().getResourceManager()
                    .getResource(modelFile).orElseThrow().open()) {
                OmzModel m = OmzModel.load(in);
                pose = new float[m.poseSize()];
                tmpPose = new float[m.poseSize()];
                skinMat = new float[m.boneCount * 12];
                outPos = new float[m.vertexCount * 3];
                outNrm = new float[m.vertexCount * 3];
                model = m;
            } catch (IOException | RuntimeException e) {
                loadFailed = true;
                OmzMod.LOGGER.error("Could not load {}", modelFile, e);
            }
        }
        return model;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return texture;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        OmzModel m = getModel();
        if (m != null) {
            entity.animator.buildPose(m, partialTick, pose, tmpPose);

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
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));

            xf[0] = mat.m00(); xf[1] = mat.m10(); xf[2] = mat.m20(); xf[3] = mat.m30();
            xf[4] = mat.m01(); xf[5] = mat.m11(); xf[6] = mat.m21(); xf[7] = mat.m31();
            xf[8] = mat.m02(); xf[9] = mat.m12(); xf[10] = mat.m22(); xf[11] = mat.m32();
            nxf[0] = nmat.m00(); nxf[1] = nmat.m10(); nxf[2] = nmat.m20();
            nxf[3] = nmat.m01(); nxf[4] = nmat.m11(); nxf[5] = nmat.m21();
            nxf[6] = nmat.m02(); nxf[7] = nmat.m12(); nxf[8] = nmat.m22();
            // Skinning + pose-stack transform in a single multi-threaded pass over the unique vertices.
            m.skin(pose, skinMat, outPos, outNrm, xf, nxf);

            final int[] idx = m.indices;
            final float[] uv = m.uv;
            for (int i = 0; i < idx.length; i += 3) {
                int a = idx[i], b = idx[i + 1], c = idx[i + 2];
                put(vc, a, uv, overlay, packedLight);
                put(vc, b, uv, overlay, packedLight);
                put(vc, c, uv, overlay, packedLight);
                put(vc, c, uv, overlay, packedLight);   // degenerate 4th vertex -> quad
            }
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);   // name tag
    }

    private void put(VertexConsumer vc, int v, float[] uv, int overlay, int light) {
        vc.vertex(outPos[v * 3], outPos[v * 3 + 1], outPos[v * 3 + 2])
          .color(255, 255, 255, 255)
          .uv(uv[v * 2], uv[v * 2 + 1])
          .overlayCoords(overlay)
          .uv2(light)
          .normal(outNrm[v * 3], outNrm[v * 3 + 1], outNrm[v * 3 + 2])
          .endVertex();
    }
}
