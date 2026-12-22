package claudepet;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class PetMod implements ClientModInitializer {
    public static class Config {
        public boolean talk = false, offhand = false;
        public double volume = 0.8;
        public String apiKey = "";
    }

    public static Config config = new Config();
    static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("claudepet");
    static final Identifier SKIN = Identifier.fromNamespaceAndPath("claudepet", "skin");
    static boolean hasSkin;
    static Vec3 pet;

    @Override
    public void onInitializeClient() {
        try { config = new Gson().fromJson(Files.readString(DIR.resolve("config.json")), Config.class); }
        catch (Exception e) { config = new Config(); }

        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Claude Pet settings", InputConstants.Type.KEYSYM, InputConstants.KEY_L, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) mc.setScreen(new PetScreen());
            if (mc.player == null) { pet = null; return; }
            // float about 2 blocks behind and beside the player
            Vec3 look = Vec3.directionFromRotation(0, mc.player.getYRot());
            Vec3 target = mc.player.position().add(look.x * 1.5 - look.z * 1.2, 1.2, look.z * 1.5 + look.x * 1.2);
            if (pet == null || pet.distanceTo(target) > 12) pet = target;
            else pet = pet.lerp(target, 0.12);
        });

        // while talk mode is on, your chat goes to the pet and NOT to the server
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!config.talk) return true;
            say("You -> Claude: " + message);
            Brain.ask(message);
            return false;
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("claudepet", "pet"), PetMod::draw);

        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (!hasSkin && Files.exists(DIR.resolve("skin.png")) && mc.getTextureManager() != null) loadSkin();
        });
    }

    static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), false);
    }

    static void save() {
        try {
            Files.createDirectories(DIR);
            Files.writeString(DIR.resolve("config.json"), new Gson().toJson(config));
        } catch (Exception e) { say("Could not save settings"); }
    }

    static void importSkin(Path file) {
        try {
            BufferedImage in = ImageIO.read(file.toFile());
            if (in == null) { say("Use a PNG or JPG picture"); return; }
            double s = 64.0 / Math.max(in.getWidth(), in.getHeight());
            int w = Math.max(1, (int) (in.getWidth() * s)), h = Math.max(1, (int) (in.getHeight() * s));
            BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            var g = out.createGraphics();
            g.drawImage(in, (64 - w) / 2, (64 - h) / 2, w, h, null);
            g.dispose();
            Files.createDirectories(DIR);
            ImageIO.write(out, "png", DIR.resolve("skin.png").toFile());
            loadSkin();
            say("New pet skin set!");
        } catch (Exception e) { say("Could not load that picture"); }
    }

    static void loadSkin() {
        try (InputStream in = Files.newInputStream(DIR.resolve("skin.png"))) {
            NativeImage image = NativeImage.read(in);
            Minecraft.getInstance().getTextureManager().register(SKIN, new DynamicTexture(() -> "claudepet", image));
            hasSkin = true;
        } catch (Exception e) { say("Could not load the saved skin"); }
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || pet == null) return;
        int sw = g.guiWidth(), sh = g.guiHeight();
        if (config.offhand) {
            if (mc.options.getCameraType().isFirstPerson() && mc.player.getOffhandItem().isEmpty())
                icon(g, sw / 6 - 32, sh - 70, 64);
            return;
        }
        var cam = mc.gameRenderer.getMainCamera();
        Vec3 to = pet.subtract(cam.position());
        if (to.dot(Vec3.directionFromRotation(cam.xRot(), cam.yRot())) <= 0.2) return; // behind you
        Vec3 p = mc.gameRenderer.projectPointToScreen(pet);
        int size = (int) Math.max(12, Math.min(96, sh / (to.length() * 3)));
        icon(g, (int) ((p.x + 1) / 2 * sw) - size / 2, (int) ((1 - p.y) / 2 * sh) - size / 2, size);
    }

    static void icon(GuiGraphics g, int x, int y, int size) {
        if (hasSkin) {
            g.blit(RenderPipelines.GUI_TEXTURED, SKIN, x, y, 0, 0, size, size, 64, 64, 64, 64);
        } else { // default look: orange blob with eyes
            g.fill(x, y, x + size, y + size, 0xFFD97757);
            int e = Math.max(2, size / 8);
            g.fill(x + size / 4, y + size / 3, x + size / 4 + e, y + size / 3 + e * 2, 0xFF000000);
            g.fill(x + size * 3 / 4 - e, y + size / 3, x + size * 3 / 4, y + size / 3 + e * 2, 0xFF000000);
        }
    }
}
