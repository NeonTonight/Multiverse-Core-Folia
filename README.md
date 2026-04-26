<p align="center">
<img src="config/multiverse-banner.png" alt="Multiverse Logo">
</p>

[![Modrinth](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/modrinth_vector.svg)](https://modrinth.com/plugin/multiverse-core)
[![Hangar](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/hangar_vector.svg)](https://hangar.papermc.io/Multiverse/Multiverse-Core)
[![Bukkit](https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/cozy/available/bukkit_vector.svg)](https://dev.bukkit.org/projects/multiverse-core)
[![Spigot](https://raw.githubusercontent.com/intergrav/devins-badges/refs/heads/v3/assets/cozy/available/spigot_vector.svg)](https://www.spigotmc.org/resources/multiverse-core.390/)

[![Release](https://img.shields.io/github/v/release/multiverse/multiverse-core)](https://github.com/Multiverse/Multiverse-Core/releases/latest)
[![Pre-Release](https://img.shields.io/github/v/release/multiverse/multiverse-core?include_prereleases&label=Pre-release)](https://github.com/Multiverse/Multiverse-Core/releases)
[![Discord](https://img.shields.io/discord/325459248047980545?label=Discord&logo=discord)](https://discord.gg/NZtfKky)
[![Donate on Github Sponsor](https://img.shields.io/badge/Github%20Sponsor-Donate-pink?logo=githubsponsors)](https://github.com/sponsors/Multiverse)
[![Donate on Open Collective](https://img.shields.io/badge/Open%20Collective-Donate-blue?style=flat&logo=opencollective)](https://opencollective.com/multiverse-plugins)

# About

[Multiverse](https://modrinth.com/plugin/multiverse-core) was created at the dawn of Bukkit multiworld support. It has since then grown into a **complete world management solution!** Multiverse provides the easiest to use world management solution for your Minecraft server, big or small, and with great addons like [Portals](https://dev.bukkit.org/projects/multiverse-portals) and [NetherPortals](https://dev.bukkit.org/projects/multiverse-netherportals/), what's not to love!

Now it's time to create your very own Multiverse server, do check out our [Wiki](https://github.com/Multiverse/Multiverse-Core/wiki) and [Usage Guide](https://github.com/Multiverse/Multiverse-Core/wiki/Basics) to get started. Feel free to hop onto our [Discord](https://discord.gg/NZtfKky) if you have any question or just want to have a chat with us!

## Amazing sub-modules available:

* [Multiverse-NetherPortals](https://github.com/Multiverse/Multiverse-NetherPortals) -> Have separate nether and end worlds for each of your overworlds!
* [Multiverse-Portals](https://github.com/Multiverse/Multiverse-Portals) -> Make custom portals to go to any destination!
* [Multiverse-Inventories](https://github.com/Multiverse/Multiverse-Inventories) -> Have separated players stats and inventories per world or per group of worlds.
* [Multiverse-SignPortals](https://github.com/Multiverse/Multiverse-SignPortals) -> Signs as teleporters!

## Usage Guide

We have a cool new website hosting our Wiki: https://mvplugins.org

## Folia support in this build

This build includes an experimental Folia compatibility layer for Minecraft 1.21.x servers.
Folia does not work like normal Bukkit/Paper: there is no single main server thread that can safely touch every
world, chunk, player, and server setting. Work must run on the correct Folia thread:

* player and entity work runs on that entity's scheduler
* block, chunk, and location checks run on the destination region scheduler
* server-wide settings, such as gamerules and world border changes, run on the global region scheduler
* slow external work, such as dumps or HTTP requests, runs asynchronously and then returns to the correct scheduler

Because of this, this build also locks a command sender while a Multiverse async command is still finishing. For example,
if a player starts a teleport that needs async work, that same player cannot immediately run another Multiverse command
until the first command completes. This avoids duplicate actions and helps reduce abuse around delayed teleport/economy
flows.

### Folia custom dimensions

Folia does not support Multiverse's old runtime world creation/loading flow through Bukkit's `WorldCreator#createWorld`.
Commands that depend on that behavior are intentionally unavailable on Folia:

* `/mv create`
* `/mv load`
* `/mv unload`
* `/mv delete`
* `/mv regen`
* `/mv clone`

Instead, this build supports a custom-dimension workflow. A dimension must be prepared before restart, loaded by the
server during startup, and then imported into Multiverse after the restart.

Example: importing an existing overworld-style folder named `bdworld` as `neon:bdworld`.

1. Put the `bdworld` folder beside your normal server world folders.
2. Run:

   ```text
   /mv dimension prepare bdworld neon:bdworld
   ```

3. Restart the server.
4. Import the already-loaded dimension into Multiverse:

   ```text
   /mv dimension import neon:bdworld normal
   ```

5. Teleport to it:

   ```text
   /mvtp NeonTonight bdworld
   /mvtp NeonTonight neon:bdworld
   ```

The `prepare` command copies world data folders such as `region`, `entities`, `poi`, and `data` into the server's
custom dimension path and writes a datapack for that dimension. The source folder is left in place.

Useful custom-dimension commands:

```text
/mv dimension list
/mv dimension status neon:bdworld
/mv dimension prepare bdworld neon:bdworld
/mv dimension import neon:bdworld normal
```

After import, dimensions can use normal Multiverse configuration where the Bukkit/Folia API supports it, including
aliases, spawn settings, gamerules, difficulty, PVP, weather behavior, world border settings, and teleport destinations.
Runtime loading/unloading is still not supported on Folia.

## Building
Simply build the source with Gradle:
```
./gradlew build
```

## Contributing

**Want to help improve Multiverse?** There are several ways you can support and contribute to the project.
* Take a look at our "Bug: Unconfirmed" issues, where you can find issues that need extra testing and investigation.
* Want others to love Multiverse too? You can join the [Multiverse Discord community](https://discord.gg/NZtfKky) and help others with issues and setup!
* A Multiverse guru? You can update our [Wiki](https://github.com/Multiverse/multiverse-web) with your latest tip, tricks and guides! The wiki open for all to edit and improve.
* Love coding? You could look at ["State: Open to PR"](https://github.com/Multiverse/Multiverse-Core/labels/State%3A%20Open%20to%20PR) and ["Resolution: Accepted"](https://github.com/Multiverse/Multiverse-Core/labels/Resolution%3A%20Accepted) issues. We're always happy to receive bug fixes and feature additions as [pull requests](https://www.freecodecamp.org/news/how-to-make-your-first-pull-request-on-github-3/).
* If you'd like to make a financial contribution to the project, do consider donating to our [Github Sponsors](https://github.com/sponsors/Multiverse) or [Open Collective](https://opencollective.com/multiverse-plugins)!

Additionally, we would like to give a big thanks to everyone that has supported Multiverse over the years, as well as those in the years to come. Thank you!

## License
Multiverse-Core is licensed under BSD-3-Clause License. Please see [LICENSE.md](LICENSE.md) for more info.
