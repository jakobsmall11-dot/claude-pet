package claudepet;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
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

    @Override
    public void onInitializeClient() {
        try { config = new Gson().fromJson(Files.readString(DIR.resolve("config.json")), Config.class); }
        catch (Exception e) { config = new Config(); }

        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Claude Pet settings", InputConstants.Type.KEYSYM, InputConstants.KEY_L, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) mc.setScreen(new PetScreen());
            PetModel.tick(mc);
        });

        // while talk mode is on, your chat goes to the pet and NOT to the server
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!config.talk) return true;
            say("You -> Claude: " + message);
            Brain.ask(message);
            return false;
        });

        WorldRenderEvents.AFTER_ENTITIES.register(PetModel::render);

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
        // only the off hand version is flat; the walking pet is drawn by PetModel
        if (mc.player != null && config.offhand && mc.options.getCameraType().isFirstPerson()
                && mc.player.getOffhandItem().isEmpty())
            icon(g, g.guiWidth() / 6 - 32, g.guiHeight() - 70, 64);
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
