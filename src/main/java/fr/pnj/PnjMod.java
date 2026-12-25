package fr.pnj;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiFunction;

public class PnjMod implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(Squad::tickAll);
        ServerLifecycleEvents.SERVER_STOPPING.register(Squad::removeAll);

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
            Commands.literal("pnj")
                // En solo : libre. Sur un serveur dédié : réservé aux opérateurs.
                .requires(s -> !s.getServer().isDedicatedServer()
                        || Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(s))
                .then(Commands.literal("spawn")
                    .then(Commands.argument("nombre", IntegerArgumentType.integer(1, 64))
                        .then(Commands.argument("forme", StringArgumentType.word())
                            .executes(c -> run(c, (squad, p) -> squad.spawn(p,
                                    IntegerArgumentType.getInteger(c, "nombre"),
                                    StringArgumentType.getString(c, "forme")))))))
                .then(Commands.literal("forme").then(Commands.argument("v", StringArgumentType.word())
                    .executes(c -> run(c, (squad, p) -> squad.setFormation(arg(c))))))
                .then(Commands.literal("joueur").then(Commands.argument("v", StringArgumentType.word())
                    .executes(c -> run(c, (squad, p) -> squad.setLeader(arg(c))))))
                .then(Commands.literal("cible").then(Commands.argument("v", StringArgumentType.word())
                    .executes(c -> run(c, (squad, p) -> squad.setTarget(arg(c))))))
                .then(Commands.literal("preparer").then(Commands.argument("v", StringArgumentType.word())
                    .executes(c -> run(c, (squad, p) -> squad.prepare(arg(c))))))
                // Envoyé par la reconnaissance vocale
                .then(Commands.literal("voix").then(Commands.argument("v", StringArgumentType.word())
                    .executes(c -> run(c, (squad, p) -> { squad.aim(p); return squad.order(arg(c)); }))))
                .then(Commands.literal("stop").executes(c -> run(c, (squad, p) -> squad.order("stop"))))
                .then(Commands.literal("retirer").executes(c -> run(c, (squad, p) -> squad.remove(p.level().getServer()))))
        ));
    }

    private static String arg(CommandContext<CommandSourceStack> c) {
        return StringArgumentType.getString(c, "v");
    }

    private static int run(CommandContext<CommandSourceStack> c, BiFunction<Squad, ServerPlayer, String> action)
            throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String message = action.apply(Squad.of(player), player);
        c.getSource().sendSuccess(() -> Component.literal("[PNJ] " + message), false);
        return 1;
    }
}
