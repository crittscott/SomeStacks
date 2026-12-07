package com.github.crittscott.somestacks.command;

import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.function.Function;

/** Render command syntax without client implementation dependencies. */
public final class ClientRenderCommandSyntax {
    /** The root literal of the client render commands. */
    public static final String ROOT = "ss";

    /** The literal of the subcommand that sets or resets one item's render override. */
    public static final String ITEM = "item";

    /** The literal of the subcommand that writes override files. */
    public static final String WRITE = "write";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The form naming the server's gen mod list. */
    public static final String LIST = "list";

    /** Argument name of the item id. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id. */
    public static final String ARG_MODE = "mode";

    /** Argument name of the render scale. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the X render offset. */
    public static final String ARG_X = "x";

    /** Argument name of the Y render offset. */
    public static final String ARG_Y = "y";

    /** Argument name of the Z render offset. */
    public static final String ARG_Z = "z";

    /** Argument name of the namespace to dump. */
    public static final String ARG_MODID = "modid";

    /** The operation a parsed render command performs. */
    public enum Action {
        /** Set an item's mode with the default scale and no offset. */
        ITEM_DEFAULT,
        /** Set an item's mode and scale with no offset. */
        ITEM_SCALE,
        /** Set an item's mode, scale, and X and Y offset, with zero Z offset. */
        ITEM_XY,
        /** Set an item's mode, scale, and X, Y, and Z offset. */
        ITEM_XYZ,
        /** Remove an item's user override. */
        RESET,
        /** Save the user override layer. */
        WRITE_CHANGED,
        /** Dump every installed namespace the server does not disable. */
        WRITE_ALL,
        /** Dump the namespaces on the server's generation list. */
        WRITE_LIST,
        /** Dump one named namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code /ss item} and {@code /ss write} command trees.
     *
     * @param <S> the command source type
     * @param dispatcher the dispatcher to register into
     * @param commandFor the command that runs each action
     * @param itemSuggestions suggestions for the item id argument
     * @param namespaceSuggestions suggestions for the namespace argument
     */
    public static <S> void register(
            CommandDispatcher<S> dispatcher,
            Function<Action, Command<S>> commandFor,
            SuggestionProvider<S> itemSuggestions,
            SuggestionProvider<S> namespaceSuggestions) {
        dispatcher.register(
                LiteralArgumentBuilder.<S>literal(ROOT)
                        .then(itemTree(commandFor, itemSuggestions))
                        .then(writeTree(commandFor, namespaceSuggestions)));
    }

    private static <S> LiteralArgumentBuilder<S> itemTree(
            Function<Action, Command<S>> commandFor, SuggestionProvider<S> itemSuggestions) {
        RequiredArgumentBuilder<S, Float> z =
                RequiredArgumentBuilder.<S, Float>argument(ARG_Z, offsetArg())
                        .executes(commandFor.apply(Action.ITEM_XYZ));
        RequiredArgumentBuilder<S, Float> y =
                RequiredArgumentBuilder.<S, Float>argument(ARG_Y, offsetArg())
                        .executes(commandFor.apply(Action.ITEM_XY))
                        .then(z);
        RequiredArgumentBuilder<S, Float> x =
                RequiredArgumentBuilder.<S, Float>argument(ARG_X, offsetArg()).then(y);
        RequiredArgumentBuilder<S, Float> scale =
                RequiredArgumentBuilder.<S, Float>argument(
                                ARG_SCALE,
                                FloatArgumentType.floatArg(
                                        OverrideJsonCodec.MIN_SCALE, OverrideJsonCodec.MAX_SCALE))
                        .executes(commandFor.apply(Action.ITEM_SCALE))
                        .then(x);
        RequiredArgumentBuilder<S, String> mode =
                RequiredArgumentBuilder.<S, String>argument(ARG_MODE, StringArgumentType.word())
                        .suggests((ctx, builder) ->
                                SharedSuggestionProvider.suggest(
                                        Arrays.stream(RenderMode.values()).map(RenderMode::getId),
                                        builder))
                        .executes(commandFor.apply(Action.ITEM_DEFAULT))
                        .then(scale);
        RequiredArgumentBuilder<S, ResourceLocation> item =
                RequiredArgumentBuilder.<S, ResourceLocation>argument(
                                ARG_ITEM, ResourceLocationArgument.id())
                        .suggests(itemSuggestions)
                        .then(
                                LiteralArgumentBuilder.<S>literal("reset")
                                        .executes(commandFor.apply(Action.RESET)))
                        .then(mode);
        return LiteralArgumentBuilder.<S>literal(ITEM).then(item);
    }

    private static FloatArgumentType offsetArg() {
        return FloatArgumentType.floatArg(
                OverrideJsonCodec.MIN_OFFSET, OverrideJsonCodec.MAX_OFFSET);
    }

    private static <S> LiteralArgumentBuilder<S> writeTree(
            Function<Action, Command<S>> commandFor, SuggestionProvider<S> namespaceSuggestions) {
        return LiteralArgumentBuilder.<S>literal(WRITE)
                .then(
                        LiteralArgumentBuilder.<S>literal("changed")
                                .executes(commandFor.apply(Action.WRITE_CHANGED)))
                .then(
                        LiteralArgumentBuilder.<S>literal(ALL)
                                .executes(commandFor.apply(Action.WRITE_ALL)))
                .then(
                        LiteralArgumentBuilder.<S>literal(LIST)
                                .executes(commandFor.apply(Action.WRITE_LIST)))
                .then(
                        RequiredArgumentBuilder.<S, String>argument(
                                        ARG_MODID, StringArgumentType.word())
                                .suggests(namespaceSuggestions)
                                .executes(commandFor.apply(Action.WRITE_NAMESPACE)));
    }
}
