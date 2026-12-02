package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.ServerConfig.Section;
import com.github.crittscott.somestacks.ServerConfig.Setting;
import com.github.crittscott.somestacks.ServerConfig.Settings;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.annotation.Nullable;

/** Forge's native world policy, published into common gameplay on the server thread. */
public final class ForgeServerConfig {
    private static final Settings DEFAULTS = Settings.defaults();

    /**
     * The per-world {@code SERVER} config spec: one section per {@link Section} and one value per
     * shared {@link Setting}, with that setting's comment and default.
     */
    public static final ForgeConfigSpec SPEC;

    private static final Map<Setting, ForgeConfigSpec.ConfigValue<?>> VALUES =
            new EnumMap<>(Setting.class);
    private static volatile @Nullable MinecraftServer server;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        for (Section section : Section.values()) {
            builder.comment(section.comment().toArray(String[]::new)).push(section.key());
            for (Setting setting : section.settings()) {
                VALUES.put(
                        setting,
                        define(builder.comment(setting.comment().toArray(String[]::new)), setting));
            }
            builder.pop();
        }
        SPEC = builder.build();
    }

    private ForgeServerConfig() {}

    /** Declares one shared setting; Forge adds the range line to bounded integers itself. */
    @SuppressWarnings("unchecked")
    private static ForgeConfigSpec.ConfigValue<?> define(
            ForgeConfigSpec.Builder builder, Setting setting) {
        Object fallback = setting.get(DEFAULTS);
        return switch (setting.kind()) {
            case INTEGER ->
                    builder.defineInRange(
                            setting.key(), (int) (Integer) fallback, setting.min(), setting.max());
            case BOOLEAN -> builder.define(setting.key(), (boolean) (Boolean) fallback);
            case STRINGS -> {
                List<String> strings = (List<String>) fallback;
                yield builder.defineListAllowEmpty(
                        List.of(setting.key()), () -> strings, value -> value instanceof String);
            }
        };
    }

    /**
     * Registers the spec as the per-world {@code SERVER} config and listens for its load and file
     * reload events; runs once from the mod constructor. Publication waits for {@link #start}.
     *
     * @param modBus the mod's own event bus, on which Forge posts this config's events
     */
    // Retain the 1.20.1 mod loading context; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SPEC);
        modBus.addListener((ModConfigEvent.Loading event) -> queuePublication());
        modBus.addListener((ModConfigEvent.Reloading event) -> queuePublication());
    }

    /**
     * Forge has loaded the world's server config before ServerAboutToStartEvent. A reload reads the
     * values Forge currently holds, which its config lifecycle keeps in step with the file.
     *
     * @param startingServer the server about to start; queued config events publish to it until
     *     {@link #stop}, and its players are sent policy changes
     */
    public static void start(MinecraftServer startingServer) {
        server = startingServer;
        ServerConfig.start(
                () -> Optional.of(read()),
                ForgeServerConfig::save,
                () -> ServerLifecycle.syncAllPlayers(startingServer));
    }

    /** Forgets the stopped server, so a config event queued for it no longer publishes. */
    public static void stop() {
        server = null;
    }

    /**
     * Publishes policy on the server thread, logging it only when it changed. Forge posts config
     * events on this mod's own bus only for configs this mod registered, which is {@link #SPEC}
     * alone, so every event is about the world's policy.
     */
    // The live server captured at queue time must still be the running one; identity is the
    // meaning.
    @SuppressWarnings("ReferenceEquality")
    private static void queuePublication() {
        MinecraftServer expected = server;
        if (expected == null) return;
        expected.execute(() -> {
            if (server != expected || !SPEC.isLoaded()) return;
            ServerLifecycle.reloadPolicy(expected, false);
        });
    }

    // The static initializer defines a value for every setting, since every setting belongs to a
    // section.
    @SuppressWarnings("NullAway")
    private static Settings read() {
        return Settings.from(setting -> VALUES.get(setting).get());
    }

    // The static initializer defines a value for every setting, since every setting belongs to a
    // section.
    @SuppressWarnings("NullAway")
    private static void save(Settings settings) {
        for (Setting setting : Setting.values()) {
            setIfChanged(VALUES.get(setting), setting.get(settings));
        }
        SPEC.save();
    }

    @SuppressWarnings("unchecked")
    private static void setIfChanged(ForgeConfigSpec.ConfigValue<?> value, Object replacement) {
        if (!value.get().equals(replacement)) {
            ((ForgeConfigSpec.ConfigValue<Object>) value).set(replacement);
        }
    }
}
