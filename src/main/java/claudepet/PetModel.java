package claudepet;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public class PetModel {
    static final Identifier PLAIN = Identifier.fromNamespaceAndPath("claudepet", "plain");
    static Vec3 pos, old;
    static float yaw, step, oldStep, swing;
    static boolean looking;
    private static boolean madeTexture;

    // runs 20 times a second: move toward a spot in front of the player
    static void tick(Minecraft mc) {
        if (mc.player == null) { pos = null; return; }
        Vec3 look = Vec3.directionFromRotation(0, mc.player.getYRot());
        Vec3 target = mc.player.position().add(look.x * 2.8 + look.z * 1.2, 0, look.z * 2.8 - look.x * 1.2);
        if (pos == null || pos.distanceTo(target) > 12) pos = old = target;
        old = pos;
        oldStep = step;
        Vec3 d = target.subtract(pos);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        double move = flat > 0.3 ? Math.min(flat * 0.25, 0.6) : 0;
        double nx = pos.x, nz = pos.z;
        if (move > 0) {
            nx += d.x / flat * move;
            nz += d.z / flat * move;
        }
        double mx = mc.player.getX() - mc.player.xo, mz = mc.player.getZ() - mc.player.zo;
        looking = mx * mx + mz * mz < 0.001; // you stopped
        if (move > 0 && !looking) {
            yaw = (float) Math.toDegrees(Math.atan2(d.x, d.z));
        } else {
            yaw = (float) Math.toDegrees(Math.atan2(mc.player.getX() - nx, mc.player.getZ() - nz));
        }
        pos = new Vec3(nx, pos.y + d.y * 0.4, nz);
        step += (float) move * 5;
        swing = (float) Math.min(1, move * 6);
    }

    static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || mc.player == null) return;
        boolean held = PetMod.config.offhand;
        if (held && (!mc.options.getCameraType().isFirstPerson() || !mc.player.getOffhandItem().isEmpty())) return;
        if (!madeTexture) {
            NativeImage img = new NativeImage(1, 1, false);
            img.setPixel(0, 0, 0xFFD97757);
            mc.getTextureManager().register(PLAIN, new DynamicTexture(() -> "claudepet plain", img));
            madeTexture = true;
        }
        float t = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 p = old.lerp(pos, t).subtract(context.worldState().cameraRenderState.pos);
        float angle = held ? 0 : (float) Math.sin(oldStep + (step - oldStep) * t) * 40 * swing;
        float facing = yaw;
        if (held) { // sit in the bottom left of the view, where the off hand is
            var cam = mc.gameRenderer.getMainCamera();
            Vec3 forward = Vec3.directionFromRotation(cam.xRot(), cam.yRot());
            Vec3 left = Vec3.directionFromRotation(0, cam.yRot() - 90);
            Vec3 up = Vec3.directionFromRotation(cam.xRot() - 90, cam.yRot());
            p = forward.scale(0.7).add(left.scale(0.55)).add(up.scale(-0.46));
            facing = 180 - cam.yRot() + 25;
        }

        // skipping: a little hop for each step
        float hop = held ? 0 : (float) Math.abs(Math.sin((oldStep + (step - oldStep) * t) * 0.5)) * 0.35f * swing;
        // tip the body up or down so the eyes point at yours
        float tilt = 0;
        if (!held && looking) {
            Vec3 eyes = mc.player.getEyePosition(t).subtract(old.lerp(pos, t).add(0, 0.55, 0));
            tilt = (float) -Math.toDegrees(Math.atan2(eyes.y, Math.sqrt(eyes.x * eyes.x + eyes.z * eyes.z)));
        }

        PoseStack m = context.matrices();
        m.pushPose();
        m.translate(p.x, p.y + hop, p.z);
        m.mulPose(Axis.YP.rotationDegrees(facing));
        if (held) m.scale(0.45f, 0.45f, 0.45f);

        m.pushPose();
        m.translate(0, 0.5f, 0);
        m.mulPose(Axis.XP.rotationDegrees(tilt));
        m.translate(0, -0.5f, 0);
        // body (your picture goes on every side if you added one)
        Identifier body = PetMod.hasSkin ? PetMod.SKIN : PLAIN;
        box(context, body, -0.25f, 0.25f, -0.25f, 0.25f, 0.75f, 0.25f);
        if (!PetMod.hasSkin) { // eyes (black)
            box(context, null, -0.14f, 0.52f, 0.25f, -0.07f, 0.66f, 0.26f);
            box(context, null, 0.07f, 0.52f, 0.25f, 0.14f, 0.66f, 0.26f);
        }
        m.popPose();
        // two legs that swing
        for (int side = -1; side <= 1; side += 2) {
            m.pushPose();
            m.translate(side * 0.12f, 0.25f, 0);
            m.mulPose(Axis.XP.rotationDegrees(angle * side));
            box(context, PLAIN, -0.07f, -0.25f, -0.07f, 0.07f, 0, 0.07f);
            m.popPose();
        }
        m.popPose();
    }

    // draws one textured box; a null texture means solid black
    private static void box(WorldRenderContext context, Identifier texture,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        int color = texture == null ? 0xFF000000 : 0xFFFFFFFF;
        VertexConsumer v = context.consumers().getBuffer(RenderTypes.entityCutoutNoCull(texture == null ? PLAIN : texture));
        PoseStack.Pose pose = context.matrices().last();
        face(v, pose, color, 0, 0, 1,  x0, y0, z1,  x1, y0, z1,  x1, y1, z1,  x0, y1, z1);
        face(v, pose, color, 0, 0, -1, x1, y0, z0,  x0, y0, z0,  x0, y1, z0,  x1, y1, z0);
        face(v, pose, color, 1, 0, 0,  x1, y0, z1,  x1, y0, z0,  x1, y1, z0,  x1, y1, z1);
        face(v, pose, color, -1, 0, 0, x0, y0, z0,  x0, y0, z1,  x0, y1, z1,  x0, y1, z0);
        face(v, pose, color, 0, 1, 0,  x0, y1, z1,  x1, y1, z1,  x1, y1, z0,  x0, y1, z0);
        face(v, pose, color, 0, -1, 0, x0, y0, z0,  x1, y0, z0,  x1, y0, z1,  x0, y0, z1);
    }

    private static void face(VertexConsumer v, PoseStack.Pose pose, int color, float nx, float ny, float nz, float... c) {
        float[] uv = {0, 1, 1, 1, 1, 0, 0, 0};
        for (int i = 0; i < 4; i++) {
            v.addVertex(pose, c[i * 3], c[i * 3 + 1], c[i * 3 + 2]).setColor(color)
                    .setUv(uv[i * 2], uv[i * 2 + 1]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0xF000F0).setNormal(pose, nx, ny, nz);
        }
    }
}
