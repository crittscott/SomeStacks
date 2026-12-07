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
    /** The root literal of the command, {@code /ss}. */
    public static final String ROOT = "ss";

    /** The literal of the subcommand that sets or resets one item's render override. */
    public static final String ITEM = "item";

    /** The literal of the subcommand that writes override files and render dumps. */
    public static final String WRITE = "write";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The form naming the server's gen mod list. */
    public static final String LIST = "list";

    /** Argument name of the item identifier in {@code /ss item}. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id in {@code /ss item}. */
    public static final String ARG_MODE = "mode";

    /** Argument name of the render scale in {@code /ss item}. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the x render offset in {@code /ss item}. */
    public static final String ARG_X = "x";

    /** Argument name of the y render offset in {@code /ss item}. */
    public static final String ARG_Y = "y";

    /** Argument name of the optional z render offset in {@code /ss item}. */
    public static final String ARG_Z = "z";

    /** Argument name of the mod namespace in {@code /ss write <modid>}. */
    public static final String ARG_MODID = "modid";

    /** The command forms this syntax can execute, one per executable node of the tree. */
    public enum Action {
        /** {@code /ss item <item> <mode>}: set a mode with the default scale and no offset. */
        ITEM_DEFAULT,
        /** {@code /ss item <item> <mode> <scale>}: set a mode and scale with no offset. */
        ITEM_SCALE,
        /** {@code /ss item <item> <mode> <scale> <x> <y>}: set a mode, scale and x/y offset. */
        ITEM_XY,
        /** {@code /ss item <item> <mode> <scale> <x> <y> <z>}: as {@link #ITEM_XY} plus z. */
        ITEM_XYZ,
        /** {@code /ss item <item> reset}: remove the item's user override. */
        RESET,
        /** {@code /ss write changed}: save the user override layer. */
        WRITE_CHANGED,
        /** {@code /ss write all}: dump every installed namespace that is not disabled. */
        WRITE_ALL,
        /** {@code /ss write list}: dump the configured list of namespaces. */
        WRITE_LIST,
        /** {@code /ss write <modid>}: dump one namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code /ss item} and {@code /ss write} trees on a dispatcher, with each
     * executable node running the command supplied for its {@link Action}.
     *
     * @param <S> the command source type of the dispatcher
     * @param dispatcher the dispatcher to register the {@link #ROOT} literal on
     * @param commandFor supplies the command to run for each action; called once per executable
     *     node while the tree is built
     * @param itemSuggestions suggests values for the {@link #ARG_ITEM} argument
     * @param namespaceSuggestions suggests values for the {@link #ARG_MODID} argument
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
