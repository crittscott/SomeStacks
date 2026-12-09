package com.github.crittscott.somestacks.client;

import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_ITEM;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_MODE;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_MODID;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_SCALE;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_X;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_Y;
import static com.github.crittscott.somestacks.command.ClientRenderCommandSyntax.ARG_Z;

import com.github.crittscott.somestacks.command.ClientRenderCommandSyntax;
import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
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

    // spotless:off
    /**
     * Registers the client {@code /ss item} and {@code /ss write} commands, which edit the user
     * render-override layer and write render-override dumps.
     *
     * @param <S> the loader's client command source type
     * @param dispatcher the loader's client command dispatcher
     * @param feedback how results are shown to the player
     */
    public static <S> void register(CommandDispatcher<S> dispatcher, Feedback<S> feedback) {
        ClientRenderCommandSyntax.register(dispatcher, action -> ctx -> switch (action) {
            case ITEM_DEFAULT -> setItem(ctx, feedback,
                    OverrideJsonCodec.DEFAULT_SCALE, RenderOffset.ZERO);
            case ITEM_SCALE -> setItem(ctx, feedback,
                    FloatArgumentType.getFloat(ctx, ARG_SCALE), RenderOffset.ZERO);
            case ITEM_XY, ITEM_XYZ -> setItem(ctx, feedback,
                    FloatArgumentType.getFloat(ctx, ARG_SCALE), new RenderOffset(
                            FloatArgumentType.getFloat(ctx, ARG_X), FloatArgumentType.getFloat(ctx, ARG_Y),
                            action == ClientRenderCommandSyntax.Action.ITEM_XYZ
                                    ? FloatArgumentType.getFloat(ctx, ARG_Z) : 0.0f));
            case RESET -> resetItem(ctx, feedback);
            case WRITE_CHANGED -> writeChanged(ctx, feedback);
            case WRITE_ALL -> dump(ctx, feedback, SsCommand.NamespaceForm.ALL, "");
            case WRITE_LIST -> dump(ctx, feedback, SsCommand.NamespaceForm.LIST, "");
            case WRITE_NAMESPACE -> dump(ctx, feedback, SsCommand.NamespaceForm.NAMED,
                    StringArgumentType.getString(ctx, ARG_MODID));
        }, (ctx, builder) -> SharedSuggestionProvider.suggest(
                BuiltInRegistries.ITEM.keySet().stream().map(ResourceLocation::toString), builder),
                (ctx, builder) -> SharedSuggestionProvider.suggest(
                        ItemRenderOverrides.installedNamespaces(), builder));
    }
    // spotless:on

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
