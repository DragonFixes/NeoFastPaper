<div align="center">

<img src="docs/assets/banner.svg" alt="NeoFastPaper" width="100%">

<br>

[![Minecraft](https://img.shields.io/badge/minecraft-26.3-298046?style=for-the-badge&colorA=191920)](https://www.minecraft.net)
[![NeoForge](https://img.shields.io/badge/neoforge-26.3-ff8b00?style=for-the-badge&colorA=191920)](https://neoforged.net)
[![Java](https://img.shields.io/badge/java-25-ff4a5c?style=for-the-badge&colorA=191920)](https://adoptium.net)
[![Build](https://img.shields.io/github/actions/workflow/status/DragonFixes/NeoFastPaper/gradle.yml?branch=26.3&style=for-the-badge&colorA=191920&label=build)](https://github.com/DragonFixes/NeoFastPaper/actions)
[![Discord](https://img.shields.io/badge/discord-join-5865f2?style=for-the-badge&colorA=191920&logo=discord&logoColor=white)](https://dsc.gg/streamline)
[![Issues](https://img.shields.io/github/issues/DragonFixes/NeoFastPaper?style=for-the-badge&colorA=191920&colorB=c8102e)](https://github.com/DragonFixes/NeoFastPaper/issues)
[![License](https://img.shields.io/badge/license-GPLv3-3a7bd5?style=for-the-badge&colorA=191920)](LICENSE.md)

**NeoFastPaper** is a hybrid Minecraft 26.3 server: [NeoForge](https://neoforged.net) mods and
[Paper](https://github.com/PaperMC/Paper)/[Purpur](https://github.com/PurpurMC/Purpur) plugins on one server.<br>
It is a fork of [Youer](https://github.com/MohistMC/Youer), with fixes and tooling from [FastPaper](https://github.com/DragonFixes/FastPaper).

[Discord](https://dsc.gg/streamline) · [Issues](https://github.com/DragonFixes/NeoFastPaper/issues) · [Loader](neofastpaper-loader/README.md) · [FastPaper](https://github.com/DragonFixes/FastPaper)

</div>

> [!IMPORTANT]
> NeoFastPaper is **not Youer, Paper or NeoForge**, and is not made or supported by MohistMC, the
> PaperMC team or the NeoForged team. Report problems on the
> [NeoFastPaper issue tracker](https://github.com/DragonFixes/NeoFastPaper/issues), not to them.

> [!WARNING]
> Back up your worlds before switching any server to a fork, and again before adding mods to a
> world that has been running without them.

## 🚀 Features

- **Mods and plugins together.** NeoForge mods go in `mods/`, Bukkit, Paper and Purpur plugins go in `plugins/`.
- **The Paper and Purpur API.** Plugins written for Paper or Purpur 26.3 load as they are.
- **Mixins that apply.** Where a Paper patch changed a method a mod hooks, NeoFastPaper puts the vanilla shape back.
- **Redundant mods are set aside.** Mods that only duplicate Paper's work (Lithium, C2ME, ScalableLux, ServerCore and similar) are moved to `delete/mods/` on start, with a reason in the log.
- **spark built in.** The spark profiler ships with the server.
- **Always up to date.** The loader downloads the newest build on every start.

## 🖥️ Server admins

### The loader (recommended)

The easiest way to run NeoFastPaper is the **loader**, `neofastpaperloader.jar`. It is a small
jar that keeps your server on the newest NeoFastPaper build. On every start it:

- prints a report: links, your OS, CPU, RAM, Java and disk, mods, plugins, worlds and past sessions;
- checks for Java 25 before downloading anything;
- downloads the newest build from `api.drak.gg` when yours is out of date, and checks its SHA-256;
- starts NeoFastPaper with tuned JVM flags, or with the flags from your own start line.

If the API can't be reached, the cached build runs.

**Get it** from
[`api.drak.gg/v1/software/server/neofastpaper/loader/latest`](https://api.drak.gg/v1/software/server/neofastpaper/loader/latest),
which always serves the newest loader. From a shell, in your server folder:

```sh
curl -L -o neofastpaperloader.jar https://api.drak.gg/v1/software/server/neofastpaper/loader/latest
# or
wget -O neofastpaperloader.jar https://api.drak.gg/v1/software/server/neofastpaper/loader/latest
```

```powershell
Invoke-WebRequest https://api.drak.gg/v1/software/server/neofastpaper/loader/latest -OutFile neofastpaperloader.jar
```

**Run it** in place of the server jar:

```sh
java -Xmx8G -jar neofastpaperloader.jar nogui
```

**On a server panel** (Pterodactyl and similar), upload `neofastpaperloader.jar` and set it as
the server jar. Keep your usual startup line: the loader passes its `-Xmx` and other JVM flags on
to the server. A stop from the panel saves the world and stops the server cleanly.

The first start writes `neofastpaper-loader.properties`, where you can pin a build, pick the
`beta` channel, set the heap or add JVM flags. See
[neofastpaper-loader/README.md](neofastpaper-loader/README.md) for every setting.

### The server jar

You can also run the server jar yourself. It needs Java 25:

```sh
java -Xms8G -Xmx8G -jar neofastpaper-26.3-<commit>-server.jar nogui
```

Builds are listed at
[`api.drak.gg/v1/software/neofastpaper/builds`](https://api.drak.gg/v1/software/neofastpaper/builds),
and the newest one downloads from
[`api.drak.gg/v1/software/neofastpaper/latest/download`](https://api.drak.gg/v1/software/neofastpaper/latest/download).

Paper's [documentation](https://docs.papermc.io) applies to plugin-side configuration, and the
[Youer documentation](https://mohistmc.com/youer/docs) to most hybrid-specific settings.
NeoFastPaper's own settings live in `nfp-configs/neofastpaper.yml`.

### 🧩 Mods

Most NeoForge mods run unchanged. When one crashes on start, the cause is usually a mixin whose
target a Paper patch changed. Report it on the
[issue tracker](https://github.com/DragonFixes/NeoFastPaper/issues) with the mod's name and version
and the full `logs/latest.log` or crash report.

Mods moved to `delete/mods/` were set aside on purpose, because Paper already does their job. The
console says which mods were moved and why. Take a mod back out of `delete/mods/` only if you know
you need it.

## 📦 Plugin and mod developers

NeoFastPaper keeps the Paper API, so plugins build against Paper's own `paper-api` artifact, and
mods build against NeoForge 26.3 as usual.

<details>
<summary><b>Gradle</b> (Kotlin DSL), for plugins</summary>

```kotlin
repositories {
    maven {
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}
```

</details>

<details>
<summary><b>Maven</b>, for plugins</summary>

```xml
<repository>
    <id>papermc</id>
    <url>https://repo.papermc.io/repository/maven-public/</url>
</repository>
```

```xml
<dependency>
    <groupId>io.papermc.paper</groupId>
    <artifactId>paper-api</artifactId>
    <version>[26.3.build,)</version>
    <scope>provided</scope>
</dependency>
```

</details>

A plugin can check for a mod with NeoForge's `ModList.get().isLoaded("<modid>")`, and a mod can
reach plugins through `Bukkit.getPluginManager()`.

## 🔨 Building from source

You need **JDK 25**, **Git** and an internet connection. Clone the repository with Git (a zip
download will not build), then on Windows run:

```bat
gradlew.bat setup
gradlew.bat :neoforge:youerJar
```

`setup` generates the patched sources (only needed once per checkout). `youerJar` builds the
server jar into `projects/youer/build/libs/` and copies it to `deploy\`. Helper scripts for the
loader and for publishing are in `scripts\`; see [AGENTS.md](AGENTS.md) for the list.

<details>
<summary>On Linux or macOS</summary>

```sh
./gradlew setup
./gradlew :neoforge:youerJar
```

</details>

## 🤝 Contributing

Open pull requests against the `26.3` branch of
[DragonFixes/NeoFastPaper](https://github.com/DragonFixes/NeoFastPaper). Minecraft sources under
`projects/youer/src` are generated: edit them, run `gradlew :neoforge:genPatches`, and commit the
changed files under `patches/`, not the sources. [AGENTS.md](AGENTS.md) has the details.

## 💬 Support

Report bugs on the [NeoFastPaper issue tracker](https://github.com/DragonFixes/NeoFastPaper/issues), and ask questions or chat on
[Discord](https://dsc.gg/streamline).

Do not report NeoFastPaper problems to Youer, Paper or NeoForge. If a bug also happens on an
unmodified build of one of them, report it there from that build.

## 📜 Credits

NeoFastPaper builds on the work of these projects:

| Project | By | What NeoFastPaper uses |
|---|---|---|
| [Youer](https://github.com/MohistMC/Youer) | MohistMC | The hybrid server NeoFastPaper is a fork of |
| [NeoForge](https://github.com/neoforged/NeoForge) | the NeoForged team | Mod loading ([84d079063](https://github.com/neoforged/NeoForge/commit/84d079063)) |
| [Paper](https://github.com/PaperMC/Paper) | the PaperMC team | The plugin API and server patches ([d03ab77e91](https://github.com/PaperMC/Paper/commit/d03ab77e91)) |
| [Purpur](https://github.com/PurpurMC/Purpur) | the PurpurMC team | Purpur's API and server changes ([e48fed001](https://github.com/PurpurMC/Purpur/commit/e48fed001)) |
| [FastPaper](https://github.com/DragonFixes/FastPaper) | DragonFixes | The loader, publishing tools and shared fixes |
| [spark](https://github.com/lucko/spark) | lucko | The bundled profiler |

## ⚖️ License

NeoFastPaper inherits its licensing from Youer and the projects above. See [LICENSE.md](LICENSE.md).

<div align="center">
<sub>Mods and plugins, one server.</sub>
</div>
