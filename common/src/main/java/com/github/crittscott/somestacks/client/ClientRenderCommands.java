package com.github.crittscott.somestacks.client;

import static com.github.crittscott.somestacks.command.SsCommand.ARG_ITEM;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_MODE;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_MODID;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_SCALE;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_X;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_Y;
import static com.github.crittscott.somestacks.command.SsCommand.ARG_Z;

import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Client-only render-authoring commands; no server packet can invoke these operations.
 *
 * <p>A dump covers every item of a namespace, which is what a Storage gallery shows, so the
 * messages about namespaces that cannot be dumped are the Storage gallery's.
 */
public final class ClientRenderCommands {
    /**
     * Results shown through vanilla's command source, for loaders whose client commands run from
     * one: success goes only to the player who ran the command, never broadcast.
     */
    public static final Feedback<CommandSourceStack> VANILLA_FEEDBACK =
            new Feedback<>() {
                @Override
                public void success(CommandSourceStack source, Component message) {
                    source.sendSuccess(() -> message, false);
                }

                @Override
                public void failure(CommandSourceStack source, Component message) {
                    source.sendFailure(message);
                }
            };

    private ClientRenderCommands() {}

    /**
     * How a loader shows command results to the player who ran the command.
     *
     * @param <S> the loader's client command source type
     */
    public interface Feedback<S> {
        /**
         * Shows a message reporting that the command, or a step of it, succeeded.
         *
         * @param source the source the command ran from
         * @param message the message to show
         */
        void success(S source, Component message);

        /**
         * Shows a message reporting why the command failed.
         *
         * @param source the source the command ran from
         * @param message the message to show
         */
        void failure(S source, Component message);
    }

    /**
     * Registers the client {@code /ss item} and {@code /ss write} commands, which edit the user
     * render-override layer and write render-override dumps.
     *
     * @param <S> the loader's client command source type
     * @param dispatcher the loader's client command dispatcher
     * @param feedback how results are shown to the player
     */
    // spotless:off
    public static <S> void register(CommandDispatcher<S> dispatcher, Feedback<S> feedback) {
        dispatcher.register(
                LiteralArgumentBuilder.<S>literal(SsCommand.COMMAND_ROOT)
                        .then(itemTree(feedback))
                        .then(writeTree(feedback)));
    }

    /**
     * {@code item <id> reset}, and {@code item <id> <mode> [scale [x y [z]]]}, where an omitted
     * scale is the default and an omitted offset is zero.
     */
    // spotless:off
    private static <S> LiteralArgumentBuilder<S> itemTree(Feedback<S> feedback) {
        RequiredArgumentBuilder<S, Float> z =
                RequiredArgumentBuilder.<S, Float>argument(ARG_Z, offsetArg())
                        .executes(ctx -> setItem(ctx, feedback,
                                FloatArgumentType.getFloat(ctx, ARG_SCALE),
                                offset(ctx, FloatArgumentType.getFloat(ctx, ARG_Z))));
        RequiredArgumentBuilder<S, Float> y =
                RequiredArgumentBuilder.<S, Float>argument(ARG_Y, offsetArg())
                        .executes(ctx -> setItem(ctx, feedback,
                                FloatArgumentType.getFloat(ctx, ARG_SCALE), offset(ctx, 0.0f)))
                        .then(z);
        RequiredArgumentBuilder<S, Float> x =
                RequiredArgumentBuilder.<S, Float>argument(ARG_X, offsetArg()).then(y);
        RequiredArgumentBuilder<S, Float> scale =
                RequiredArgumentBuilder.<S, Float>argument(ARG_SCALE, FloatArgumentType.floatArg(
                                OverrideJsonCodec.MIN_SCALE, OverrideJsonCodec.MAX_SCALE))
                        .executes(ctx -> setItem(ctx, feedback,
                                FloatArgumentType.getFloat(ctx, ARG_SCALE), RenderOffset.ZERO))
                        .then(x);
        RequiredArgumentBuilder<S, String> mode =
                RequiredArgumentBuilder.<S, String>argument(ARG_MODE, StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(RenderMode.values()).map(RenderMode::getId), builder))
                        .executes(ctx -> setItem(ctx, feedback,
                                OverrideJsonCodec.DEFAULT_SCALE, RenderOffset.ZERO))
                        .then(scale);
        RequiredArgumentBuilder<S, ResourceLocation> item =
                RequiredArgumentBuilder.<S, ResourceLocation>argument(
                                ARG_ITEM, ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                BuiltInRegistries.ITEM.keySet().stream().map(ResourceLocation::toString),
                                builder))
                        .then(LiteralArgumentBuilder.<S>literal("reset")
                                .executes(ctx -> resetItem(ctx, feedback)))
                        .then(mode);
        return LiteralArgumentBuilder.<S>literal(SsCommand.COMMAND_ITEM).then(item);
    }
    // spotless:on

    /** {@code write changed}, and {@code write all|list|<modid>}. */
    // spotless:off
    private static <S> LiteralArgumentBuilder<S> writeTree(Feedback<S> feedback) {
        return LiteralArgumentBuilder.<S>literal(SsCommand.COMMAND_WRITE)
                .then(LiteralArgumentBuilder.<S>literal("changed")
                        .executes(ctx -> writeChanged(ctx, feedback)))
                .then(LiteralArgumentBuilder.<S>literal(SsCommand.ALL)
                        .executes(ctx -> dump(ctx, feedback, SsCommand.NamespaceForm.ALL, "")))
                .then(LiteralArgumentBuilder.<S>literal(SsCommand.LIST)
                        .executes(ctx -> dump(ctx, feedback, SsCommand.NamespaceForm.LIST, "")))
                .then(RequiredArgumentBuilder.<S, String>argument(ARG_MODID, StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                ItemRenderOverrides.installedNamespaces(), builder))
                        .executes(ctx -> dump(ctx, feedback, SsCommand.NamespaceForm.NAMED,
                                StringArgumentType.getString(ctx, ARG_MODID))));
    }
    // spotless:on

    private static FloatArgumentType offsetArg() {
        return FloatArgumentType.floatArg(
                OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET);
    }

    /** The offset the command's X and Y arguments give, with {@code z}. */
    private static RenderOffset offset(CommandContext<?> ctx, float z) {
        return new RenderOffset(
                FloatArgumentType.getFloat(ctx, ARG_X), FloatArgumentType.getFloat(ctx, ARG_Y), z);
    }

    private static <S> int setItem(
            CommandContext<S> ctx, Feedback<S> feedback, float scale, RenderOffset offset) {
        ResourceLocation itemId = ctx.getArgument(ARG_ITEM, ResourceLocation.class);
        if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
            feedback.failure(
                    ctx.getSource(),
                    Component.translatable("somestacks.command.unknown_item", itemId));
            return 0;
        }

        String modeString = StringArgumentType.getString(ctx, ARG_MODE);
        RenderMode mode = RenderMode.fromString(modeString);
        if (mode == null) {
            feedback.failure(
                    ctx.getSource(),
                    Component.translatable(
                            "somestacks.command.unknown_render_mode",
                            modeString,
                            Arrays.stream(RenderMode.values())
                                    .map(RenderMode::getId)
                                    .collect(Collectors.joining(", "))));
            return 0;
        }

        ItemRenderOverrides.putUser(itemId, new ItemRenderConfig(mode, scale, offset));
        feedback.success(
                ctx.getSource(),
                Component.translatable(
                        "somestacks.command.override_set",
                        itemId.toString(),
                        modeString,
                        scale,
                        offset.x(),
                        offset.y(),
                        offset.z()));
        return 1;
    }

    private static <S> int resetItem(CommandContext<S> ctx, Feedback<S> feedback) {
        ResourceLocation itemId = ctx.getArgument(ARG_ITEM, ResourceLocation.class);
        if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
            feedback.failure(
                    ctx.getSource(),
                    Component.translatable("somestacks.command.unknown_item", itemId));
            return 0;
        }

        ItemRenderOverrides.removeUser(itemId);
        feedback.success(
                ctx.getSource(),
                Component.translatable("somestacks.command.override_reset", itemId.toString()));
        return 1;
    }

    /**
     * Runs one namespace form of {@code ss write}: chooses through the server gallery's own rule,
     * against the namespaces this client has items in and the server's synchronized lists, reports
     * what is dumped and skipped, then writes the dump files.
     */
    private static <S> int dump(
            CommandContext<S> ctx,
            Feedback<S> feedback,
            SsCommand.NamespaceForm form,
            String named) {
        RenderGalleryGenerator.Kind kind = RenderGalleryGenerator.Kind.STORAGE;
        SsCommand.NamespaceSelection selection =
                SsCommand.selectNamespaces(
                        form,
                        named,
                        kind,
                        ItemRenderOverrides.installedNamespaces(),
                        ClientServerSettings.genMods(),
                        ClientServerSettings::isDisabled);
        Component failure = selection.failure();
        if (failure != null) {
            feedback.failure(ctx.getSource(), failure);
            return 0;
        }
        feedback.success(
                ctx.getSource(),
                Component.translatable("somestacks.command.dumping", selection.chosen().size()));
        SsCommand.Skips.report(
                selection.skips(kind), line -> feedback.success(ctx.getSource(), line));
        ItemRenderOverrides.handleDumpRequest(selection.chosen());
        return 1;
    }

    /**
     * Saves the user override layer, failing with nothing written while the file on disk cannot be
     * read.
     */
    private static <S> int writeChanged(CommandContext<S> ctx, Feedback<S> feedback) {
        ItemRenderOverrides.WriteResult result = ItemRenderOverrides.writeUserFile();
        if (!result.written()) {
            feedback.failure(ctx.getSource(), result.message());
            return 0;
        }
        feedback.success(ctx.getSource(), result.message());
        return 1;
    }
}
