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
    /** The command root, {@code /ss}. */
    public static final String ROOT = "ss";

    /** The literal of the {@code /ss item} subcommand, which sets or resets an item's profile. */
    public static final String ITEM = "item";

    /** The literal of the {@code /ss write} subcommand, which writes override files. */
    public static final String WRITE = "write";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The form naming the server's gen mod list. */
    public static final String LIST = "list";

    /** Argument name of the item id in {@code /ss item}. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id in {@code /ss item}. */
    public static final String ARG_MODE = "mode";

    /** Argument name of the render scale in {@code /ss item}. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the x offset in {@code /ss item}. */
    public static final String ARG_X = "x";

    /** Argument name of the y offset in {@code /ss item}. */
    public static final String ARG_Y = "y";

    /** Argument name of the z offset in {@code /ss item}. */
    public static final String ARG_Z = "z";

    /** Argument name of the namespace in {@code /ss write <modid>}. */
    public static final String ARG_MODID = "modid";

    /** Which command form ran, telling the client implementation what to do. */
    public enum Action {
        /** {@code /ss item <item> <mode>}: sets the mode with the default scale and no offset. */
        ITEM_DEFAULT,

        /** {@code /ss item <item> <mode> <scale>}: sets the mode and scale with no offset. */
        ITEM_SCALE,

        /** {@code /ss item <item> <mode> <scale> <x> <y>}: sets mode, scale, and an x/y offset. */
        ITEM_XY,

        /** {@code /ss item <item> <mode> <scale> <x> <y> <z>}: sets mode, scale, and offset. */
        ITEM_XYZ,

        /** {@code /ss item <item> reset}: removes the item's user override. */
        RESET,

        /** {@code /ss write changed}: writes the user override file. */
        WRITE_CHANGED,

        /** {@code /ss write all}: dumps every installed namespace the server does not disable. */
        WRITE_ALL,

        /** {@code /ss write list}: dumps the profiles of the server's gallery mod list. */
        WRITE_LIST,

        /** {@code /ss write <modid>}: dumps one namespace's profiles. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code /ss item} and {@code /ss write} command trees.
     *
     * @param <S> the command source type
     * @param dispatcher the dispatcher to register with
     * @param commandFor gives the command to run for each form
     * @param itemSuggestions suggests item ids for the {@code item} argument
     * @param namespaceSuggestions suggests namespaces for the {@code modid} argument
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
