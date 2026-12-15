package net.advquests;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.advquests.config.AdvQuestsConfig;
import net.advquests.config.Glob;
import net.advquests.generator.CriteriaItemResolver;
import net.advquests.generator.QuestGenerator;
import net.advquests.generator.RewardResolver;
import net.advquests.sync.AdvancementSync;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

@Mod(AdvQuests.MOD_ID)
public final class AdvQuests {
    public static final String MOD_ID = "advquests";
    private static final Logger LOGGER = LogUtils.getLogger();

    public AdvQuests() {
        // ServerStartingEvent roda DEPOIS dos advancements serem carregados e ANTES do FTB Quests ler
        // config/ftbquests/quests (ele le no ServerStartedEvent). Entao os arquivos gerados aqui ja
        // entram no carregamento normal do FTB Quests.
        MinecraftForge.EVENT_BUS.addListener(this::onServerStarting);
        MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
        AdvancementSync.register();

        // So no cliente: redireciona a tela de advancements para o FTB Quests.
        // A classe e referenciada apenas aqui, entao nunca e carregada em servidor dedicado.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            net.advquests.client.AdvancementScreenRedirect.register();
        }
    }

    private void onServerStarting(ServerStartingEvent event) {
        try {
            AdvQuestsConfig config = AdvQuestsConfig.load(configDir());
            if (!config.enabled || !config.regenerateOnStart) {
                LOGGER.info("[advquests] Automatic generation is disabled in the config.");
                return;
            }
            QuestGenerator.Result r = generate(event.getServer(), config, false);
            LOGGER.info("[advquests] Generated {} groups, {} chapters and {} quests ({} with item tasks; {} old chapters removed).",
                    r.groups(), r.chapters(), r.quests(), r.itemQuests().size(), r.removedChapters());
        } catch (Exception e) {
            LOGGER.error("[advquests] Failed to generate quests from advancements", e);
        }
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal(MOD_ID)
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("regenerate")
                        .executes(c -> regenerateCommand(c.getSource(), false))
                        .then(Commands.literal("reset_layout")
                                .executes(c -> regenerateCommand(c.getSource(), true))))
                .then(Commands.literal("tabs")
                        .executes(c -> tabsCommand(c.getSource(), null))
                        .then(Commands.argument("modid", StringArgumentType.word())
                                .executes(c -> tabsCommand(c.getSource(), StringArgumentType.getString(c, "modid"))))));
    }

    private static int regenerateCommand(CommandSourceStack source, boolean resetLayout) {
        try {
            AdvQuestsConfig config = AdvQuestsConfig.load(configDir());
            if (!config.enabled) {
                source.sendFailure(tr("advquests.command.disabled", "advquests is disabled in config/%s", AdvQuestsConfig.FILE_NAME));
                return 0;
            }
            MinecraftServer server = source.getServer();

            // 1) Salva o mundo ANTES de gerar: assim o FTB Quests grava o progresso dos times e qualquer edicao
            //    pendente do questbook agora, e nao num autosave depois, por cima dos arquivos novos.
            server.saveEverything(true, false, true);

            QuestGenerator.Result r = generate(server, config, resetLayout);

            // 2) Recarrega o questbook do FTB Quests. Precisa rodar como SERVIDOR: executado como jogador, o
            //    FTB Quests recusa o reload se o jogador nao estiver no modo de edicao.
            int reloaded = server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withSuppressedOutput(), "ftbquests reload");

            source.sendSuccess(() -> tr("advquests.command.regenerate.success",
                    "Generated %s groups, %s chapters and %s quests (%s with item tasks) from advancements.",
                    r.groups(), r.chapters(), r.quests(), r.itemQuests().size()).withStyle(ChatFormatting.GREEN), true);
            if (reloaded <= 0) {
                source.sendFailure(tr("advquests.command.regenerate.reload_failed",
                        "Could not reload FTB Quests; the new quests will appear after a server restart."));
            }
            return r.quests();
        } catch (Exception e) {
            LOGGER.error("[advquests] /advquests regenerate failed", e);
            source.sendFailure(tr("advquests.command.regenerate.error", "Error generating quests: %s", String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * Lista as abas de advancements (raizes) com a referencia a usar em "match"/"exclude" e o grupo em que
     * cada uma cai com a config atual. Clicar na referencia copia para a area de transferencia.
     */
    private static int tabsCommand(CommandSourceStack source, String modid) {
        try {
            AdvQuestsConfig config = AdvQuestsConfig.load(configDir());
            List<Advancement> roots = source.getServer().getAdvancements().getAllAdvancements().stream()
                    .filter(a -> a.getParent() == null && a.getDisplay() != null)
                    .filter(a -> modid == null || a.getId().getNamespace().equals(modid))
                    .sorted(Comparator.comparing(a -> a.getId().toString()))
                    .toList();
            if (roots.isEmpty()) {
                source.sendFailure(modid == null
                        ? tr("advquests.command.tabs.none", "No advancement tabs found.")
                        : tr("advquests.command.tabs.none_mod", "No advancement tabs from mod \"%s\".", modid));
                return 0;
            }

            source.sendSuccess(() -> (modid == null
                    ? tr("advquests.command.tabs.header", "%s advancement tab(s) (click a reference to copy it):", roots.size())
                    : tr("advquests.command.tabs.header_mod", "%s advancement tab(s) from %s (click a reference to copy it):",
                            roots.size(), modid))
                    .withStyle(ChatFormatting.GOLD), false);

            for (Advancement root : roots) {
                String rootId = root.getId().toString();
                String ref = Glob.tabReference(rootId);

                MutableComponent line = Component.literal(" " + ref).withStyle(st -> st
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, ref))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                tr("advquests.command.tabs.hover", "Click to copy\nRoot: %s", rootId))));
                line.append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY));
                line.append(root.getDisplay().getTitle().copy().withStyle(ChatFormatting.WHITE));
                line.append(Component.literal(" -> ").withStyle(ChatFormatting.DARK_GRAY));

                if (config.isTabExcluded(rootId)) {
                    line.append(tr("advquests.command.tabs.excluded", "ignored (exclude)").withStyle(ChatFormatting.RED));
                } else {
                    AdvQuestsConfig.GroupMatch m = config.findGroup(rootId);
                    if (m.group() == null) {
                        line.append(tr("advquests.command.tabs.no_group", "no group").withStyle(ChatFormatting.GRAY));
                    } else if (m.pattern() == null) {
                        line.append(Component.literal(m.group().id + " (default_group)").withStyle(ChatFormatting.GRAY));
                    } else {
                        line.append(Component.literal(m.group().id).withStyle(ChatFormatting.GREEN));
                        line.append(Component.literal(" via \"" + m.pattern() + "\"").withStyle(ChatFormatting.GRAY));
                    }
                }
                source.sendSuccess(() -> line, false);
            }
            return roots.size();
        } catch (Exception e) {
            LOGGER.error("[advquests] /advquests tabs failed", e);
            source.sendFailure(tr("advquests.command.tabs.error", "Error listing tabs: %s", String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static QuestGenerator.Result generate(MinecraftServer server, AdvQuestsConfig config, boolean resetLayout)
            throws java.io.IOException {
        RewardResolver rewards = config.showRewards ? new RewardResolver(server, config.maxRewardItems) : null;
        CriteriaItemResolver items = !"off".equalsIgnoreCase(config.itemDisplay)
                ? new CriteriaItemResolver(server, config.maxItemTasks) : null;
        QuestGenerator.Result result = new QuestGenerator(config, configDir(), rewards, items)
                .generate(server.getAdvancements().getAllAdvancements(), resetLayout);
        AdvancementSync.setItemQuests(server, result.itemQuests());
        return result;
    }

    /**
     * Mensagem traduzivel com fallback em ingles: o mod roda so no servidor, entao clientes sem o mod
     * (sem os arquivos de idioma) veem o texto em ingles em vez da chave crua.
     */
    private static MutableComponent tr(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(key, fallback, args);
    }

    private static Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }
}
