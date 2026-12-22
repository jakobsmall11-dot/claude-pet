package claudepet;

import net.minecraft.client.Minecraft;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class Brain {
    static void ask(String question) {
        String q = " " + question.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "") + " ";
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        String a;
        if (q.contains(" hi ") || q.contains(" hello ") || q.contains(" hey ")) a = "Hi! I'm happy to see you!";
        else if (q.contains(" name ")) a = "I'm Claude, your little pet.";
        else if (q.contains(" joke ")) a = "Why can't the Ender Dragon read a book? It always starts at the End.";
        else if (q.contains(" where ") || q.contains(" coords ")) a = "We're at " + player.blockPosition().toShortString() + ".";
        else if (q.contains(" health ") || q.contains(" hp ")) a = "You have " + (int) Math.ceil(player.getHealth()) + " health points.";
        else if (q.contains(" time ") || q.contains(" night ") || q.contains(" day ")) {
            long t = player.level().getDayTime() % 24000;
            a = t < 12000 ? "It's daytime." : "It's getting dark or it's night. Be careful!";
        }
        else if (q.contains(" love ") || q.contains(" cute ")) a = "Aww, thank you!";
        else a = "I don't know that one. Try hi, joke, where, health or time.";
        PetMod.say("Claude: " + a);
        speak(a);
    }

    // reads the reply out loud with the computer's built-in voice
    private static void speak(String text) {
        double v = PetMod.config.volume;
        if (v <= 0) return;
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        try {
            ProcessBuilder pb;
            if (os.contains("win")) {
                pb = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                        "Add-Type -AssemblyName System.Speech; [Console]::InputEncoding=[Text.Encoding]::UTF8;"
                        + "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; $s.Volume=" + (int) (v * 100)
                        + "; $s.Speak([Console]::In.ReadToEnd())");
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("say", "-f", "-");
                text = "[[volm " + String.format(Locale.ROOT, "%.2f", v) + "]] " + text.replace("[[", "");
            } else {
                pb = new ProcessBuilder("espeak", "-a", String.valueOf((int) (v * 200)), "--stdin");
            }
            Process p = pb.redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (OutputStream out = p.getOutputStream()) { out.write(text.getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception e) { PetMod.say("(No computer voice found)"); }
    }
}
