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
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.function.Function;

/** Render command syntax without client implementation dependencies. */
public final class ClientRenderCommandSyntax {
    /** The literal that roots the client render commands, {@code /ss}. */
    public static final String ROOT = "ss";

    /** The literal of the per-item override subcommand, {@code /ss item}. */
    public static final String ITEM = "item";

    /** The literal of the file-writing subcommand, {@code /ss write}. */
    public static final String WRITE = "write";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The form naming the server's gen mod list. */
    public static final String LIST = "list";

    /** The argument name of the item identifier in {@code /ss item}. */
    public static final String ARG_ITEM = "item";

    /** The argument name of the render mode, one of the {@link RenderMode} ids. */
    public static final String ARG_MODE = "mode";

    /**
     * The argument name of the render scale, bounded by {@link OverrideJsonCodec#MIN_SCALE} and
     * {@link OverrideJsonCodec#MAX_SCALE}.
     */
    public static final String ARG_SCALE = "scale";

    /** The argument name of the x render offset, bounded by the override file's offset range. */
    public static final String ARG_X = "x";

    /** The argument name of the y render offset, bounded by the override file's offset range. */
    public static final String ARG_Y = "y";

    /** The argument name of the z render offset, bounded by the override file's offset range. */
    public static final String ARG_Z = "z";

    /** The argument name of the namespace in {@code /ss write <modid>}. */
    public static final String ARG_MODID = "modid";

    /** The command a parsed {@code /ss} line runs; the registering caller supplies each one. */
    public enum Action {
        /** {@code /ss item <item> <mode>}: sets the mode with the default scale and no offset. */
        ITEM_DEFAULT,
        /** {@code /ss item <item> <mode> <scale>}: sets the mode and scale with no offset. */
        ITEM_SCALE,
        /** {@code /ss item <item> <mode> <scale> <x> <y>}: sets mode, scale, and x/y offset. */
        ITEM_XY,
        /** {@code /ss item <item> <mode> <scale> <x> <y> <z>}: also sets the z offset. */
        ITEM_XYZ,
        /** {@code /ss item <item> reset}: removes the item's user override. */
        RESET,
        /** {@code /ss write changed}: saves the user override layer. */
        WRITE_CHANGED,
        /** {@code /ss write all}: dumps every installed namespace the server has not disabled. */
        WRITE_ALL,
        /** {@code /ss write list}: dumps the namespaces in the server's gen-mods list. */
        WRITE_LIST,
        /** {@code /ss write <modid>}: dumps one namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code /ss item} and {@code /ss write} command trees on a dispatcher.
     *
     * @param <S> the command source type of the dispatcher
     * @param dispatcher the dispatcher that receives the {@code /ss} tree
     * @param commandFor the command to execute for each {@link Action}
     * @param itemSuggestions suggestions for the item identifier argument
     * @param namespaceSuggestions suggestions for the namespace argument of {@code /ss write}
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
        RequiredArgumentBuilder<S, Identifier> item =
                RequiredArgumentBuilder.<S, Identifier>argument(ARG_ITEM, IdentifierArgument.id())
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
