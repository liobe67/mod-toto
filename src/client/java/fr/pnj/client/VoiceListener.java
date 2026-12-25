package fr.pnj.client;

import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;
import java.nio.file.Files;
import java.nio.file.Path;

/** Écoute le micro et traduit les phrases françaises en ordres (hors ligne, avec Vosk). */
class VoiceListener {
    private static final String GRAMMAR = "[\"stop\", \"halte\", \"arrêtez\", \"en formation\", \"en rang\", "
            + "\"suivez moi\", \"imitez moi\", \"copiez moi\", \"baladez vous\", \"repos\", "
            + "\"attaquez\", \"au combat\", \"allez\", \"en avant\", \"tout droit\", \"accroupissez vous\", "
            + "\"baissez vous\", \"debout\", \"sautez\", \"[unk]\"]";

    private volatile Thread thread;

    synchronized void toggle() {
        if (thread != null) { stop(); say("Micro coupé"); return; }
        Path model = FabricLoader.getInstance().getConfigDir().resolve("pnj/model-fr");
        if (!Files.isDirectory(model.resolve("am"))) {
            say("Modèle vocal introuvable. Place-le dans config/pnj/model-fr (voir LISEZMOI).");
            return;
        }
        thread = new Thread(() -> listen(model), "pnj-micro");
        thread.setDaemon(true);
        thread.start();
    }

    synchronized void stop() {
        thread = null;
    }

    private void listen(Path path) {
        AudioFormat format = new AudioFormat(16000f, 16, 1, true, false);
        try (Model model = new Model(path.toString());
             Recognizer recognizer = new Recognizer(model, 16000f, GRAMMAR);
             TargetDataLine line = AudioSystem.getTargetDataLine(format)) {
            line.open(format);
            line.start();
            say("Micro activé : parle !");
            byte[] buffer = new byte[3200];
            while (thread == Thread.currentThread()) {
                int read = line.read(buffer, 0, buffer.length);
                if (recognizer.acceptWaveForm(buffer, read)) {
                    handle(JsonParser.parseString(recognizer.getResult()).getAsJsonObject()
                            .get("text").getAsString());
                }
            }
        } catch (Throwable e) {
            say("Erreur micro : " + e.getMessage());
            synchronized (this) { if (thread == Thread.currentThread()) thread = null; }
        }
    }

    private void handle(String text) {
        String order = null;
        if (text.contains("stop") || text.contains("halte") || text.contains("arrêtez")) order = "stop";
        else if (text.contains("accroupissez") || text.contains("baissez")) order = "accroupi";
        else if (text.contains("debout")) order = "debout";
        else if (text.contains("sautez")) order = "saut";
        else if (text.contains("tout droit")) order = "toutdroit";
        else if (text.contains("formation") || text.contains("en rang")) order = "formation";
        else if (text.contains("suivez")) order = "suivre";
        else if (text.contains("imitez") || text.contains("copiez")) order = "imiter";
        else if (text.contains("baladez") || text.contains("repos")) order = "passif";
        else if (text.contains("attaquez") || text.contains("combat")) order = "attaque";
        else if (text.contains("allez") || text.contains("en avant")) order = "go";
        if (order == null) return;
        String command = "pnj voix " + order;
        Minecraft.getInstance().execute(() -> {
            var player = Minecraft.getInstance().player;
            if (player != null) player.connection.sendCommand(command);
        });
    }

    private static void say(String message) {
        Minecraft.getInstance().execute(() -> {
            var player = Minecraft.getInstance().player;
            if (player != null) player.sendSystemMessage(Component.literal("[PNJ] " + message));
        });
    }
}
