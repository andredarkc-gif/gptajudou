package br.speedrunner;

import br.speedrunner.learning.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.command.arguments.EntityArgument;
import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.container.ChestContainer;
import net.minecraft.inventory.container.ClickType;
import net.minecraft.inventory.container.ContainerType;
import net.minecraft.inventory.container.SimpleNamedContainerProvider;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.text.StringTextComponent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod("speedrunnerai")
public class SpeedrunnerMod {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, "speedrunnerai");
    public static final RegistryObject<EntityType<SpeedrunnerEntity>> SPEEDRUNNER = ENTITIES.register("speedrunner",
            () -> EntityType.Builder.<SpeedrunnerEntity>of(SpeedrunnerEntity::new, EntityClassification.MISC)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build("speedrunner"));

    public SpeedrunnerMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) ->
                e.put(SPEEDRUNNER.get(), SpeedrunnerEntity.createAttributes().build()));
        bus.addListener((FMLClientSetupEvent e) -> ClientSetup.init());
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener((FMLServerStoppingEvent e) -> SpeedrunnerBrain.flush());
    }

    private void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("speedrunner").requires(s -> s.hasPermission(2))
                .then(Commands.literal("invocar").executes(this::spawn))
                .then(Commands.literal("bussola")
                        .executes(c -> compass(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .executes(c -> compass(c, EntityArgument.getPlayer(c, "jogador")))))
                .then(Commands.literal("status").executes(c -> {
                    SpeedrunnerEntity s = SpeedrunnerEntity.current;
                    say(c, s == null || !s.isAlive() ? "Nenhum speedrunner carregado." : s.status());
                    return 1;
                }))
                .then(Commands.literal("aprendizado")
                        .executes(c -> learning(c, "estatisticas"))
                        .then(Commands.literal("estrategias").executes(c -> learning(c, "estrategias")))
                        .then(Commands.literal("conhecimentos").executes(c -> learning(c, "conhecimentos")))
                        .then(Commands.literal("salvar").executes(c -> {
                            SpeedrunnerBrain.flush();
                            say(c, "Memória salva em " + SpeedrunnerBrain.file());
                            return 1;
                        }))
                        .then(Commands.literal("perfil")
                                .then(Commands.argument("nome", StringArgumentType.word()).executes(c -> {
                                    if (active()) {
                                        say(c, "Remova o speedrunner antes de trocar de perfil.");
                                        return 0;
                                    }
                                    SpeedrunnerBrain.useProfile(StringArgumentType.getString(c, "nome"));
                                    say(c, "Perfil em uso: " + SpeedrunnerBrain.file().getFileName());
                                    return 1;
                                })))
                        .then(Commands.literal("limpar").then(Commands.literal("confirmar").executes(c -> {
                            SpeedrunnerBrain.learner().memory.clear();
                            SpeedrunnerBrain.flush();
                            say(c, "Memória de aprendizado apagada. As recompensas configuradas continuam.");
                            return 1;
                        }))))
                .then(Commands.literal("tempo").executes(c -> {
                    if (active()) say(c, SpeedrunnerEntity.current.status().split(" \\| ")[0]);
                    StringBuilder records = new StringBuilder("Recordes:");
                    SpeedrunnerBrain.learner().memory.stats.forEach((k, v) -> {
                        if (k.startsWith("best."))
                            records.append(String.format(" %s %02d:%02d |", k.substring(5), v.intValue() / 60, v.intValue() % 60));
                    });
                    say(c, records.toString());
                    return 1;
                }))
                .then(Commands.literal("inventario").executes(this::inventory))
                .then(Commands.literal("remover").executes(c -> {
                    if (active()) {
                        if (!SpeedrunnerEntity.current.isFinished()) SpeedrunnerEntity.current.endLearning("removido");
                        SpeedrunnerEntity.current.remove();
                    }
                    SpeedrunnerEntity.current = null;
                    say(c, "Speedrunner removido.");
                    return 1;
                })));
    }

    private static void say(CommandContext<CommandSource> c, String msg) {
        c.getSource().sendSuccess(new StringTextComponent(msg), false);
    }

    private static boolean active() {
        return SpeedrunnerEntity.current != null && SpeedrunnerEntity.current.isAlive();
    }

    private static int learning(CommandContext<CommandSource> c, String view) {
        Learner l = SpeedrunnerBrain.learner();
        LearningMemory m = l.memory;
        if (view.equals("estrategias")) {
            for (Goal g : Goal.values()) {
                StringBuilder line = new StringBuilder(g.description + ":");
                for (String s : g.strategies) {
                    LearningMemory.Strategy a = m.strategies.get(g.name() + "|*|" + s);
                    line.append(" ").append(s).append(" [").append(l.stateOf(g, s));
                    if (a != null) line.append(String.format(" %d/%d, valor %.1f", a.successes, a.tries, a.value));
                    line.append("]");
                }
                say(c, line.toString());
            }
        } else if (view.equals("conhecimentos")) {
            if (m.knowledge.isEmpty()) say(c, "Nenhum conhecimento descoberto ainda.");
            java.util.List<LearningMemory.Knowledge> all = new java.util.ArrayList<>(m.knowledge.values());
            for (LearningMemory.Knowledge k : all.subList(Math.max(0, all.size() - 10), all.size()))
                say(c, "- " + k.text + " (evidências: " + k.evidence + ")");
        } else {
            long good = m.knowledge.values().stream().filter(k -> k.text.contains("funciona")).count();
            long bad = m.knowledge.values().stream().filter(k -> k.text.startsWith("Evitar")).count();
            say(c, String.format("Partidas %.0f | vitórias %.0f | mortes %.0f | recompensa total %.0f",
                    m.stat("games"), m.stat("wins"), m.stat("deaths"), m.stat("reward")));
            say(c, String.format("Experiências %d | conhecimentos %d | estratégias boas %d, ruins %d",
                    m.experiences.size(), m.knowledge.size(), good, bad));
            say(c, String.format("Tarefas concluídas %.0f, falhas %.0f | travamentos %.0f",
                    m.stat("tasksOk"), m.stat("tasksFailed"), m.stat("stagnations")));
            for (String h : m.history.subList(Math.max(0, m.history.size() - 5), m.history.size())) say(c, h);
        }
        return 1;
    }

    private int spawn(CommandContext<CommandSource> c) throws CommandSyntaxException {
        SpeedrunnerEntity old = SpeedrunnerEntity.current;
        if (old != null && old.isAlive() && old.getServer() == c.getSource().getServer()) {
            say(c, "Já existe um speedrunner. Use /speedrunner remover.");
            return 0;
        }
        ServerPlayerEntity p = c.getSource().getPlayerOrException();
        SpeedrunnerEntity s = SPEEDRUNNER.get().create(c.getSource().getLevel());
        s.moveTo(p.getX() + 2, p.getY(), p.getZ(), 0, 0);
        s.setCustomName(new StringTextComponent("Speedrunner"));
        s.setCustomNameVisible(true);
        s.setPersistenceRequired();
        c.getSource().getLevel().addFreshEntity(s);
        SpeedrunnerEntity.current = s;
        SpeedrunnerBrain.learner().startGame();
        SpeedrunnerBrain.save();
        say(c, "Speedrunner invocado. Boa sorte, caçadores!");
        return 1;
    }

    private int inventory(CommandContext<CommandSource> c) throws CommandSyntaxException {
        SpeedrunnerEntity s = SpeedrunnerEntity.current;
        if (s == null || !s.isAlive()) {
            say(c, "Nenhum speedrunner carregado.");
            return 0;
        }
        Inventory view = s.snapshot();
        c.getSource().getPlayerOrException().openMenu(new SimpleNamedContainerProvider(
                (id, playerInv, p) -> new ReadOnlyChest(id, playerInv, view),
                new StringTextComponent("Inventário do Speedrunner")));
        return 1;
    }

    /** Baú só para olhar: nada pode ser retirado nem colocado. */
    static class ReadOnlyChest extends ChestContainer {
        ReadOnlyChest(int id, PlayerInventory playerInv, Inventory view) {
            super(ContainerType.GENERIC_9x5, id, playerInv, view, 5);
        }

        @Override
        public ItemStack clicked(int slot, int button, ClickType type, PlayerEntity p) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack quickMoveStack(PlayerEntity p, int slot) {
            return ItemStack.EMPTY;
        }
    }

    private int compass(CommandContext<CommandSource> c, ServerPlayerEntity target) {
        ItemStack stack = new ItemStack(Items.COMPASS);
        stack.getOrCreateTag().putBoolean("SpeedrunnerCompass", true);
        stack.setHoverName(new StringTextComponent("Bússola do Caçador"));
        if (!target.addItem(stack)) target.drop(stack, false);
        say(c, "Bússola entregue a " + target.getName().getString());
        return 1;
    }
}
