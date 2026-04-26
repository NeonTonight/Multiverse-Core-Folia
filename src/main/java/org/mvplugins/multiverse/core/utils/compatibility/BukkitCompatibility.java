package org.mvplugins.multiverse.core.utils.compatibility;

import io.vavr.control.Option;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.mvplugins.multiverse.core.utils.ReflectHelper;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Set;

/**
 * Compatibility class used to handle API changes in {@link Bukkit} class.
 *
 * @since 5.6
 */
@ApiStatus.AvailableSince("5.6")
public final class BukkitCompatibility {

    private static final Option<Method> GET_LEVEL_DIRECTORY_METHOD;
    private static final Option<Method> GET_WORLD_NAMESPACED_KEY_METHOD;
    private static final boolean FOLIA;
    private static final Set<String> VANILLA_DIMENSION_KEYS = Set.of(
            "minecraft:overworld",
            "minecraft:the_nether",
            "minecraft:the_end");

    static {
        GET_LEVEL_DIRECTORY_METHOD = Option.of(ReflectHelper.getMethod(Server.class, "getLevelDirectory"));
        GET_WORLD_NAMESPACED_KEY_METHOD = Option.of(ReflectHelper.getMethod(Bukkit.class, "getWorld", NamespacedKey.class));
        FOLIA = isClassPresent("io.papermc.paper.threadedregions.RegionizedServer");
    }

    private static boolean isClassPresent(@NotNull String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    /**
     * Checks whether the server is Folia.
     *
     * @return True if running on Folia.
     */
    public static boolean isFolia() {
        return FOLIA;
    }

    /**
     * Checks whether Bukkit runtime world management APIs are unavailable.
     *
     * @return True when create/load/unload world commands should not be exposed.
     */
    public static boolean isRuntimeWorldManagementUnsupported() {
        return isFolia();
    }

    /**
     * Gets the server's primary level directory.
     *
     * @return The level directory.
     */
    @NotNull
    public static Path getLevelDirectory() {
        Server server = Bukkit.getServer();
        return GET_LEVEL_DIRECTORY_METHOD.map(method -> ReflectHelper.invokeMethod(server, method))
                .filter(Path.class::isInstance)
                .map(Path.class::cast)
                .getOrElse(() -> server.getWorldContainer().toPath());
    }

    /**
     * Check whether the server is using the new dimension storage system introduced in PaperMC 26.1.
     * <br />
     * This is based of whether getLevelDirectory method exists in the server class,which is the main API change for
     * the new dimension storage system.
     *
     * @return True if the server is using the new dimension storage system, else false.
     *
     * @since 5.6
     */
    @ApiStatus.AvailableSince("5.6")
    public static boolean isUsingNewDimensionStorage() {
        return GET_LEVEL_DIRECTORY_METHOD
                .flatMap(method -> Option.of(ReflectHelper.invokeMethod(Bukkit.getServer(), method)))
                .isDefined();
    }

    /**
     * Gets the folder where all the worlds will be store. Before 26.1, all worlds are stored in the root directory
     * of the server, which can be obtained by {@link Server#getWorldContainer()}.
     * <br />
     * After 26.1, PaperMC changed all worlds are stored in the "[level]/dimensions/minecraft" folder under the world
     * level directory, which needs to be manually parsed.
     *
     * @return The location where all the worlds folders should be, depending on server's mc version.
     *
     * @since 5.6
     */
    @ApiStatus.AvailableSince("5.6")
    @NotNull
    public static Path getWorldFoldersDirectory() {
        return getWorldFoldersDirectory("minecraft");
    }

    /**
     * Gets the folder where world folders for the given namespace are stored.
     *
     * @param namespace The dimension namespace.
     * @return The namespace's world folder directory.
     */
    @ApiStatus.AvailableSince("5.6")
    @NotNull
    public static Path getWorldFoldersDirectory(@NotNull String namespace) {
        Server server = Bukkit.getServer();
        return GET_LEVEL_DIRECTORY_METHOD.map(method -> getLevelDirectory().resolve("dimensions").resolve(namespace))
                .getOrElse(() -> server.getWorldContainer().toPath());
    }

    /**
     * Gets the expected world data folder for a name or namespaced key.
     *
     * @param nameOrKey The world name or key.
     * @return The folder where this world's data should live.
     */
    @ApiStatus.AvailableSince("5.6")
    @NotNull
    public static Path getWorldFolderPath(@NotNull String nameOrKey) {
        NamespacedKey key = NamespacedKey.fromString(nameOrKey);
        if (key == null || !nameOrKey.contains(":")) {
            return getWorldFoldersDirectory().resolve(nameOrKey);
        }
        return getWorldFoldersDirectory(key.getNamespace()).resolve(key.getKey());
    }

    /**
     * Check if the world with the given name or namespaced key (e.g. minecraft:overworld) exists,
     * and return it if it does.
     * <br />
     * Note that some default world names have different namespaced key matched with them.
     * E.g.: world -> minecraft:overworld, world_nether -> minecraft:the_nether, world_the_end -> minecraft:the_end.
     *
     * @param nameOrKey Either a name or namespaced key string representation.
     * @return The world if it exists
     *
     * @since 5.6
     */
    @ApiStatus.AvailableSince("5.6")
    @NotNull
    public static Option<World> getWorldByNameOrKey(@NotNull String nameOrKey) {
        return Option.of(Bukkit.getWorld(nameOrKey))
                .orElse(() -> Option.of(NamespacedKey.fromString(nameOrKey))
                        .flatMap(key -> GET_WORLD_NAMESPACED_KEY_METHOD
                                .map(method -> ReflectHelper.invokeMethod(null, method, key))
                                .filter(World.class::isInstance)
                                .map(World.class::cast)));
    }

    /**
     * Gets Multiverse's stable identifier for a Bukkit world.
     * Vanilla dimensions keep their Bukkit names, while custom dimensions use namespaced keys.
     *
     * @param world The Bukkit world.
     * @return The Multiverse world identifier.
     */
    @ApiStatus.AvailableSince("5.6")
    @NotNull
    public static String getWorldIdentifier(@NotNull World world) {
        String keyString = world.getKey().toString();
        if (VANILLA_DIMENSION_KEYS.contains(keyString)) {
            return world.getName();
        }
        return keyString;
    }

    /**
     * Checks whether the identifier is a non-vanilla custom dimension key.
     *
     * @param worldIdentifier The world identifier.
     * @return True if this looks like a custom dimension key.
     */
    public static boolean isCustomDimensionIdentifier(@NotNull String worldIdentifier) {
        return worldIdentifier.contains(":") && !VANILLA_DIMENSION_KEYS.contains(worldIdentifier);
    }

    /**
     * Gets the key part after the namespace for display and aliases.
     *
     * @param worldIdentifier The world identifier.
     * @return The local key.
     */
    public static @NotNull String getLocalDimensionName(@NotNull String worldIdentifier) {
        int separator = worldIdentifier.indexOf(':');
        return separator < 0 ? worldIdentifier : worldIdentifier.substring(separator + 1);
    }
}
