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
    /** The command root literal, {@code ss}. */
    public static final String ROOT = "ss";

    /** The literal of the branch that sets or resets one item's render override. */
    public static final String ITEM = "item";

    /** The literal of the branch that writes override files. */
    public static final String WRITE = "write";

    /** Argument name of the item id in the {@code item} branch. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id in the {@code item} branch. */
    public static final String ARG_MODE = "mode";

    /** Argument name of the render scale in the {@code item} branch. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the x offset, in cell widths, in the {@code item} branch. */
    public static final String ARG_X = "x";

    /** Argument name of the y offset, in cell widths, in the {@code item} branch. */
    public static final String ARG_Y = "y";

    /** Argument name of the z offset, in cell widths, in the {@code item} branch. */
    public static final String ARG_Z = "z";

    /** Argument name of the namespace whose items {@code write <modid>} dumps. */
    public static final String ARG_MODID = "modid";

    /** Which command form ran, so the client implementation can read the arguments it carries. */
    public enum Action {
        /** {@code item <item> <mode>}: default scale, no offset. */
        ITEM_DEFAULT,
        /** {@code item <item> <mode> <scale>}: no offset. */
        ITEM_SCALE,
        /** {@code item <item> <mode> <scale> <x> <y>}: z offset zero. */
        ITEM_XY,
        /** {@code item <item> <mode> <scale> <x> <y> <z>}. */
        ITEM_XYZ,
        /** {@code item <item> reset}: removes the item's user override. */
        RESET,
        /** {@code write changed}: saves the user override file. */
        WRITE_CHANGED,
        /** {@code write all}: dumps every installed namespace. */
        WRITE_ALL,
        /** {@code write list}: dumps the namespaces in the server's gallery mod list. */
        WRITE_LIST,
        /** {@code write <modid>}: dumps one namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code ss item} and {@code ss write} branches on a dispatcher.
     *
     * @param <S> the command source type
     * @param dispatcher the dispatcher to register on
     * @param commandFor supplies the command that runs each form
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
                        LiteralArgumentBuilder.<S>literal("all")
                                .executes(commandFor.apply(Action.WRITE_ALL)))
                .then(
                        LiteralArgumentBuilder.<S>literal("list")
                                .executes(commandFor.apply(Action.WRITE_LIST)))
                .then(
                        RequiredArgumentBuilder.<S, String>argument(
                                        ARG_MODID, StringArgumentType.word())
                                .suggests(namespaceSuggestions)
                                .executes(commandFor.apply(Action.WRITE_NAMESPACE)));
    }
}
