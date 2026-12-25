package fr.pnj.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PnjScreen extends Screen {
    private static final String[] SHAPES = {"ligne", "colonne", "carre", "cercle", "triangle"};
    private static int count = 5, shape = 0;
    private static String leader = "", target = "";

    public PnjScreen() {
        super(Component.literal("Escouade de PNJ"));
    }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = Math.max(10, height / 2 - 110);
        label("Escouade de PNJ (V = micro)", x, y);

        button("-", x, y + 14, 30, () -> { count = Math.max(1, count - 1); rebuildWidgets(); });
        label("Nombre : " + count, x + 70, y + 19);
        button("+", x + 170, y + 14, 30, () -> { count = Math.min(64, count + 1); rebuildWidgets(); });

        button("Forme : " + SHAPES[shape], x, y + 36, 200, () -> {
            shape = (shape + 1) % SHAPES.length;
            send("pnj forme " + SHAPES[shape]);
            rebuildWidgets();
        });
        button("Faire apparaître", x, y + 58, 200, () -> send("pnj spawn " + count + " " + SHAPES[shape]));

        label("Joueur à suivre / imiter (vide = inchangé)", x, y + 82);
        EditBox leaderBox = box(x, y + 94, leader);
        leaderBox.setResponder(v -> leader = v.trim());
        label("Cible PvP (pseudo ou « monstres »)", x, y + 116);
        EditBox targetBox = box(x, y + 128, target);
        targetBox.setResponder(v -> target = v.trim());

        String[][] modes = {{"En formation", "formation"}, {"Suivre", "suivre"}, {"Imiter", "imiter"},
                {"Passif (balade)", "passif"}, {"Combat", "attaque"},
                {"Tout droit", "toutdroit"}};
        for (int i = 0; i < modes.length; i++) {
            String id = modes[i][1];
            button(modes[i][0], x + (i % 2) * 101, y + 150 + (i / 2) * 22, 99, () -> {
                if (leader.matches("\\w{1,16}")) send("pnj joueur " + leader);
                if (target.matches("\\w{1,16}")) send("pnj cible " + target);
                send("pnj preparer " + id);
            });
        }
        button("Stop", x + 101, y + 194, 99, () -> send("pnj stop"));
        button("Retirer les PNJ", x, y + 216, 200, () -> send("pnj retirer"));
    }

    private void button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private void label(String text, int x, int y) {
        addRenderableWidget(new StringWidget(x, y, 200, 10, Component.literal(text), font));
    }

    private EditBox box(int x, int y, String value) {
        EditBox box = new EditBox(font, x, y, 200, 18, Component.literal(""));
        box.setMaxLength(16);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private static void send(String command) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendCommand(command);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
