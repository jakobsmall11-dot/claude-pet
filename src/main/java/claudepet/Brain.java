package claudepet;

import com.google.gson.*;
import net.minecraft.client.Minecraft;

import java.io.OutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class Brain {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonArray history = new JsonArray();
    private static boolean busy;

    static void ask(String question) {
        if (PetMod.config.apiKey.isBlank()) { PetMod.say("Press L and add your API key first"); return; }
        if (busy) { PetMod.say("Claude is still thinking..."); return; }
        busy = true;

        JsonArray messages = history.deepCopy();
        messages.add(msg("user", question));
        JsonObject body = new JsonObject();
        body.addProperty("model", "claude-haiku-5-5");
        body.addProperty("max_tokens", 200);
        body.addProperty("system", "You are a small friendly pet in Minecraft Java 1.21.11. Answer in 1 to 3 short plain sentences.");
        body.add("messages", messages);

        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
                .header("content-type", "application/json")
                .header("x-api-key", PetMod.config.apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) ->
                Minecraft.getInstance().execute(() -> {
                    busy = false;
                    if (error != null) { PetMod.say("Claude: I can't reach the internet"); return; }
                    if (response.statusCode() != 200) { PetMod.say("Claude API error " + response.statusCode()); return; }
                    StringBuilder text = new StringBuilder();
                    for (JsonElement el : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("content")) {
                        JsonObject o = el.getAsJsonObject();
                        if (o.get("type").getAsString().equals("text")) text.append(o.get("text").getAsString());
                    }
                    if (text.isEmpty()) return;
                    history.add(msg("user", question));
                    history.add(msg("assistant", text.toString()));
                    while (history.size() > 10) history.remove(0);
                    PetMod.say("Claude: " + text);
                    speak(text.toString());
                }));
    }

    private static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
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
