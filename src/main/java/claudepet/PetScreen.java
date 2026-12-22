package claudepet;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class PetScreen extends Screen {
    public PetScreen() { super(Component.literal("Claude Pet")); }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = height / 2 - 60;
        var c = PetMod.config;
        addRenderableWidget(Button.builder(label("Talk to Claude", c.talk), b -> {
            c.talk = !c.talk;
            b.setMessage(label("Talk to Claude", c.talk));
        }).bounds(x, y, 200, 20).build());
        addRenderableWidget(Button.builder(label("Hold in off hand", c.offhand), b -> {
            c.offhand = !c.offhand;
            b.setMessage(label("Hold in off hand", c.offhand));
        }).bounds(x, y + 24, 200, 20).build());
        addRenderableWidget(new AbstractSliderButton(x, y + 48, 200, 20, Component.empty(), c.volume) {
            { updateMessage(); }
            @Override protected void updateMessage() {
                setMessage(Component.literal("Voice volume: " + (int) Math.round(value * 100) + "%"));
            }
            @Override protected void applyValue() { c.volume = value; }
        });
        addRenderableWidget(Button.builder(Component.literal("Remove skin"), b -> removeSkin())
                .bounds(x, y + 96, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(x, y + 120, 200, 20).build());
    }

    private static void removeSkin() {
        try {
            Files.deleteIfExists(PetMod.DIR.resolve("skin.png"));
            PetMod.hasSkin = false;
            PetMod.say("Skin removed");
        } catch (Exception e) { PetMod.say("Could not remove the skin"); }
    }

    private static Component label(String name, boolean on) {
        return Component.literal(name + ": " + (on ? "ON" : "OFF"));
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (!files.isEmpty()) PetMod.importSkin(files.get(0));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int y = height / 2 - 60;
        g.drawCenteredString(font, "Claude Pet", width / 2, y - 18, 0xFFFFFFFF);
        g.drawCenteredString(font, "Drag a PNG or JPG here to change the skin", width / 2, y + 78, 0xFFFFFF55);
    }

    @Override
    public void onClose() {
        PetMod.save();
        super.onClose();
    }
}
