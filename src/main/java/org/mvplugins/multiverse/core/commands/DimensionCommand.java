package org.mvplugins.multiverse.core.commands;

import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.CommandPermission;
import co.aikar.commands.annotation.Default;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Optional;
import co.aikar.commands.annotation.Subcommand;
import co.aikar.commands.annotation.Syntax;
import jakarta.inject.Inject;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;
import org.jvnet.hk2.annotations.Service;

import org.mvplugins.multiverse.core.command.MVCommandIssuer;
import org.mvplugins.multiverse.core.utils.compatibility.BukkitCompatibility;
import org.mvplugins.multiverse.core.world.WorldManager;
import org.mvplugins.multiverse.core.world.options.ImportWorldOptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
@Subcommand("dimension|dim")
@CommandPermission("multiverse.core.dimension")
final class DimensionCommand extends CoreCommand {

    private static final int PACK_FORMAT_1_21_11 = 80;
    private static final List<String> WORLD_DATA_FOLDERS = List.of("region", "entities", "poi", "data");
    private static final String PACK_NAME = "multiverse-dimensions";

    private final WorldManager worldManager;

    @Inject
    DimensionCommand(@NotNull WorldManager worldManager) {
        this.worldManager = worldManager;
    }

    @Subcommand("list")
    @Description("Lists loaded custom dimensions.")
    void onDimensionListCommand(MVCommandIssuer issuer) {
        List<String> customDimensions = Bukkit.getWorlds().stream()
                .map(BukkitCompatibility::getWorldIdentifier)
                .filter(BukkitCompatibility::isCustomDimensionIdentifier)
                .sorted()
                .toList();
        if (customDimensions.isEmpty()) {
            issuer.sendMessage("&cNo custom dimensions are loaded by the server.");
            return;
        }
        issuer.sendMessage("&aLoaded custom dimensions: &f" + String.join("&7, &f", customDimensions));
    }

    @Subcommand("status")
    @CommandCompletion("@mvworlds:scope=both")
    @Syntax("<dimension-key>")
    @Description("Shows whether a custom dimension is loaded and imported.")
    void onDimensionStatusCommand(
            MVCommandIssuer issuer,
            @Syntax("<dimension-key>") String dimensionKey) {
        if (!isValidDimensionKey(issuer, dimensionKey)) {
            return;
        }
        boolean loaded = BukkitCompatibility.getWorldByNameOrKey(dimensionKey).isDefined();
        boolean imported = worldManager.isWorld(dimensionKey);
        boolean folderExists = Files.isDirectory(BukkitCompatibility.getWorldFolderPath(dimensionKey));
        issuer.sendMessage("&aDimension &f" + dimensionKey);
        issuer.sendMessage("&7Loaded by server: &f" + loaded);
        issuer.sendMessage("&7Imported by Multiverse: &f" + imported);
        issuer.sendMessage("&7Data folder exists: &f" + folderExists);
    }

    @Subcommand("import")
    @CommandCompletion("@mvworlds:scope=potential @environments")
    @Syntax("<dimension-key> [environment]")
    @Description("Imports an already-loaded custom dimension into Multiverse.")
    void onDimensionImportCommand(
            MVCommandIssuer issuer,
            @Syntax("<dimension-key>") String dimensionKey,
            @Optional @Default("NORMAL") @Syntax("[environment]") World.Environment environment) {
        if (!isValidDimensionKey(issuer, dimensionKey)) {
            return;
        }
        if (BukkitCompatibility.getWorldByNameOrKey(dimensionKey).isEmpty()) {
            issuer.sendMessage("&cDimension '&6" + dimensionKey + "&c' is not loaded yet. Restart after preparing "
                    + "the datapack, then run this command again.");
            return;
        }
        worldManager.importWorld(ImportWorldOptions.worldName(dimensionKey)
                        .environment(environment)
                        .doFolderCheck(false))
                .onSuccess(world -> {
                    String alias = BukkitCompatibility.getLocalDimensionName(dimensionKey);
                    if (world.getAlias() == null || world.getAlias().isEmpty()) {
                        world.setAlias(alias);
                    }
                    issuer.sendMessage("&aImported custom dimension '&f" + dimensionKey
                            + "&a'. You can use '&f" + alias + "&a' as the friendly name.");
                })
                .onFailure(failure -> issuer.sendError(failure.getFailureMessage()));
    }

    @Subcommand("prepare")
    @Syntax("<source-folder> <dimension-key>")
    @Description("Copies an old world folder into custom-dimension storage and creates a datapack entry.")
    void onDimensionPrepareCommand(
            MVCommandIssuer issuer,
            @Syntax("<source-folder>") String sourceFolder,
            @Syntax("<dimension-key>") String dimensionKey) {
        if (!isValidDimensionKey(issuer, dimensionKey)) {
            return;
        }
        Path source = Bukkit.getWorldContainer().toPath().resolve(sourceFolder);
        Path target = BukkitCompatibility.getWorldFolderPath(dimensionKey);
        if (!Files.isDirectory(source)) {
            issuer.sendMessage("&cSource world folder does not exist: &6" + source);
            return;
        }
        if (Files.exists(target)) {
            issuer.sendMessage("&cTarget custom dimension folder already exists: &6" + target);
            return;
        }

        try {
            Files.createDirectories(target);
            int copiedFolders = copyWorldDataFolders(source, target);
            if (copiedFolders == 0) {
                issuer.sendMessage("&cNo world data folders were found in '&6" + sourceFolder + "&c'.");
                return;
            }
            writeDatapack(dimensionKey);
            issuer.sendMessage("&aPrepared '&f" + sourceFolder + "&a' as '&f" + dimensionKey + "&a'.");
            issuer.sendMessage("&eRestart the server, then run: &f/mv dimension import " + dimensionKey);
        } catch (IOException exception) {
            issuer.sendMessage("&cFailed to prepare custom dimension: &6" + exception.getMessage());
        }
    }

    private boolean isValidDimensionKey(MVCommandIssuer issuer, String dimensionKey) {
        NamespacedKey key = NamespacedKey.fromString(dimensionKey);
        if (key == null || !dimensionKey.contains(":")) {
            issuer.sendMessage("&cUse a namespaced dimension key, for example: &6neon:bdworld");
            return false;
        }
        if ("minecraft".equalsIgnoreCase(key.getNamespace())) {
            issuer.sendMessage("&cUse your own namespace instead of minecraft, for example: &6neon:" + key.getKey());
            return false;
        }
        return true;
    }

    private int copyWorldDataFolders(Path source, Path target) throws IOException {
        int copied = 0;
        for (String folderName : WORLD_DATA_FOLDERS) {
            Path sourceFolder = source.resolve(folderName);
            if (!Files.isDirectory(sourceFolder)) {
                continue;
            }
            copyFolder(sourceFolder, target.resolve(folderName));
            copied++;
        }
        return copied;
    }

    private void copyFolder(Path source, Path target) throws IOException {
        try (Stream<Path> paths = Files.walk(source)) {
            for (Path path : paths.sorted(Comparator.naturalOrder()).toList()) {
                Path relative = source.relativize(path);
                Path destination = target.resolve(relative);
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(path, destination);
                }
            }
        }
    }

    private void writeDatapack(String dimensionKey) throws IOException {
        NamespacedKey key = NamespacedKey.fromString(dimensionKey);
        Path datapackRoot = BukkitCompatibility.getLevelDirectory().resolve("datapacks").resolve(PACK_NAME);
        Files.createDirectories(datapackRoot);
        Files.writeString(datapackRoot.resolve("pack.mcmeta"), """
                {
                  "pack": {
                    "pack_format": %d,
                    "description": "Multiverse custom dimensions"
                  }
                }
                """.formatted(PACK_FORMAT_1_21_11));

        Path dimensionFile = datapackRoot
                .resolve("data")
                .resolve(key.getNamespace())
                .resolve("dimension")
                .resolve(key.getKey() + ".json");
        Files.createDirectories(dimensionFile.getParent());
        Files.writeString(dimensionFile, """
                {
                  "type": "minecraft:overworld",
                  "generator": {
                    "type": "minecraft:noise",
                    "settings": "minecraft:overworld",
                    "biome_source": {
                      "type": "minecraft:multi_noise",
                      "preset": "minecraft:overworld"
                    }
                  }
                }
                """);
    }
}
