package com.azarloo.seedcracker;

import com.azarloo.seedcracker.core.Observation;
import com.azarloo.seedcracker.core.StructureType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import java.util.List;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** /azarloo ... */
final class Commands {
    private Commands() {
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> build(Controller controller) {
        LiteralArgumentBuilder<FabricClientCommandSource> add = literal("add");
        LiteralArgumentBuilder<FabricClientCommandSource> addChunk = literal("addchunk");
        for (StructureType type : StructureType.values()) {
            if (type.addableHere) {
                add.then(literal(type.id).executes(context -> {
                    controller.addHere(type);
                    return 1;
                }));
            }
            addChunk.then(literal(type.id)
                    .then(argument("chunkX", IntegerArgumentType.integer())
                            .then(argument("chunkZ", IntegerArgumentType.integer()).executes(context -> {
                                controller.add(new Observation(type,
                                        IntegerArgumentType.getInteger(context, "chunkX"),
                                        IntegerArgumentType.getInteger(context, "chunkZ")), false);
                                return 1;
                            }))));
        }

        return literal("azarloo")
                .executes(context -> {
                    controller.requestOpen(); // opened next tick, after the chat closes
                    return 1;
                })
                .then(add)
                .then(addChunk)
                .then(literal("crack").executes(context -> {
                    controller.crack();
                    return 1;
                }))
                .then(literal("stop").executes(context -> {
                    controller.stop();
                    return 1;
                }))
                .then(literal("auto").executes(context -> {
                    controller.toggleAutoFind();
                    return 1;
                }))
                .then(literal("list").executes(context -> {
                    list(controller);
                    return 1;
                }))
                .then(literal("remove").then(argument("number", IntegerArgumentType.integer(1)).executes(context -> {
                    controller.remove(IntegerArgumentType.getInteger(context, "number"));
                    return 1;
                })))
                .then(literal("clear").executes(context -> {
                    controller.clear();
                    return 1;
                }));
    }

    private static void list(Controller controller) {
        List<Observation> observations = controller.session().observations();
        if (observations.isEmpty()) {
            controller.say("No structures saved yet.");
            return;
        }
        for (int i = 0; i < observations.size(); i++) {
            Observation o = observations.get(i);
            controller.say((i + 1) + ". " + Controller.label(o.type()) + " - block "
                    + o.chunkX() * 16 + ", " + o.chunkZ() * 16);
        }
    }
}
