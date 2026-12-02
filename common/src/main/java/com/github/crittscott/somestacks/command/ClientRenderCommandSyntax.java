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
    /** The command root literal. */
    public static final String ROOT = "ss";

    /** The literal of the subcommand that changes one item's render override. */
    public static final String ITEM = "item";

    /** The literal of the subcommand that writes override files. */
    public static final String WRITE = "write";

    /** Argument name of the item id. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id. */
    public static final String ARG_MODE = "mode";

    /** Argument name of the render scale. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the x offset, in cell widths. */
    public static final String ARG_X = "x";

    /** Argument name of the y offset, in cell widths. */
    public static final String ARG_Y = "y";

    /** Argument name of the z offset, in cell widths. */
    public static final String ARG_Z = "z";

    /** Argument name of the namespace whose overrides are written. */
    public static final String ARG_MODID = "modid";

    /** The command form a player ran, which the caller maps to the command that executes it. */
    public enum Action {
        /** {@code ss item <item> <mode>}: set the mode only. */
        ITEM_DEFAULT,
        /** {@code ss item <item> <mode> <scale>}: set the mode and scale. */
        ITEM_SCALE,
        /** {@code ss item <item> <mode> <scale> <x> <y>}: also set the x and y offset. */
        ITEM_XY,
        /** {@code ss item <item> <mode> <scale> <x> <y> <z>}: also set all three offsets. */
        ITEM_XYZ,
        /** {@code ss item <item> reset}: remove the item's override. */
        RESET,
        /** {@code ss write changed}: save the changed overrides. */
        WRITE_CHANGED,
        /** {@code ss write all}: write complete override files for every namespace. */
        WRITE_ALL,
        /** {@code ss write list}: write complete override files for the gen mod list. */
        WRITE_LIST,
        /** {@code ss write <modid>}: write the complete override file for one namespace. */
        WRITE_NAMESPACE
    }

    private ClientRenderCommandSyntax() {}

    /**
     * Registers the {@code ss item} and {@code ss write} trees under {@link #ROOT}.
     *
     * @param <S> the command source type
     * @param dispatcher the dispatcher to register with
     * @param commandFor supplies the command that executes each form
     * @param itemSuggestions suggests item ids for the item argument
     * @param namespaceSuggestions suggests namespaces for the {@code ss write} namespace argument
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
