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
    /** The command root literal, {@code /ss}. */
    public static final String ROOT = "ss";

    /** The literal of the subcommand that sets or resets one item's render override. */
    public static final String ITEM = "item";

    /** The literal of the subcommand that writes override files and dumps. */
    public static final String WRITE = "write";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The form naming the server's gen mod list. */
    public static final String LIST = "list";

    /** The argument naming the item, as a registry identifier. */
    public static final String ARG_ITEM = "item";

    /** The argument naming the render mode by its id. */
    public static final String ARG_MODE = "mode";

    /** The argument giving the render scale, within the override file's scale bounds. */
    public static final String ARG_SCALE = "scale";

    /** The argument giving the x render offset, within the override file's offset bounds. */
    public static final String ARG_X = "x";

    /** The argument giving the y render offset, within the override file's offset bounds. */
    public static final String ARG_Y = "y";

    /** The argument giving the z render offset, within the override file's offset bounds. */
    public static final String ARG_Z = "z";

    /** The argument naming the namespace whose items a dump covers. */
    public static final String ARG_MODID = "modid";

    /** Which command form ran; each executable node of the tree maps to one action. */
    public enum Action {
        /** {@code item <item> <mode>}: set the mode with the default scale and no offset. */
        ITEM_DEFAULT,
        /** {@code item <item> <mode> <scale>}: set the mode and scale with no offset. */
        ITEM_SCALE,
        /** {@code item <item> <mode> <scale> <x> <y>}: set mode, scale, and an x/y offset. */
        ITEM_XY,
        /** {@code item <item> <mode> <scale> <x> <y> <z>}: set mode, scale, and a full offset. */
        ITEM_XYZ,
        /** {@code item <item> reset}: remove the user's override for the item. */
        RESET,
        /** {@code write changed}: save the user override layer to its file. */
        WRITE_CHANGED,
        /** {@code write all}: dump every installed namespace the server has not disabled. */
        WRITE_ALL,
        /** {@code write list}: dump the usable namespaces in the server's gallery mod list. */
        WRITE_LIST,
        /** {@code write <modid>}: dump one namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code /ss item} and {@code /ss write} trees on {@code dispatcher}.
     *
     * @param <S> the command source type of the dispatcher
     * @param dispatcher the dispatcher to register on
     * @param commandFor supplies the command each action runs
     * @param itemSuggestions suggests item identifiers for the item argument
     * @param namespaceSuggestions suggests namespaces for the namespace argument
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
