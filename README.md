<div align="center">
  <h1 align="center">NeoFastPaper 26.3</h1>
  <h3 align="center">Minecraft NeoForge Hybrid server implementing the Paper/Purpur API</h3>

  <p align="center">
    <a href="https://github.com/MohistMC/Youer/stargazers">
      <img alt="GitHub Stars" src="https://img.shields.io/github/stars/MohistMC/Youer?logo=github">
    </a>
    <a href="https://neoforged.net/">
      <img alt="NeoForge" src="https://img.shields.io/badge/NeoForge-26.3.0.113-FF8B00">
    </a>
    <a href="https://www.azul.com/downloads/?version=java-25-lts#zulu">
      <img alt="JDK" src="https://img.shields.io/badge/JDK-25.0.4.1+1-007396?logo=java&logoColor=white">
    </a>
    <a href="https://docs.gradle.org/9.8.1/release-notes.html">
      <img alt="Gradle" src="https://img.shields.io/badge/Gradle-9.8.1-02303A?logo=gradle&logoColor=white">
    </a>
    <a href="https://discord.gg/mohistmc">
      <img alt="Discord" src="https://img.shields.io/discord/311256119005937665?color=5865F2&logo=discord&logoColor=white">
    </a>
  </p>
</div>

## 🚀 Features

- Hybrid server combining NeoForge mod support with Paper/Purpur API compatibility
- Seamless plugin support from Paper/Purpur ecosystem
- Optimized performance and stability for modded environments

## 🖥️ Running a server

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

Put mods in `mods/` and Bukkit/Paper plugins in `plugins/`, as with the server jar.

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

## 📊 Progress Status

✅ **Core Integration**
- [x] NeoForge ([085df7067](https://github.com/neoforged/NeoForge/commit/085df7067))
- [x] Paper ([1a995d67e6](https://github.com/PaperMC/Paper/commit/1a995d67e6))
- [x] Purpur ([e48fed001](https://github.com/PurpurMC/Purpur/commit/e48fed001))

## 📚 Documentation

- [English Documentation](https://mohistmc.com/youer/docs)
- [中文文档](https://www.mohistmc.cn/docs/youer)

## ⚙️ Technical Stack

| Component | Source                                              | Purpose        | Status |
|-----------|-----------------------------------------------------|----------------|--------|
| NeoForge  | [GitHub](https://github.com/neoforged/NeoForge.git) | Mod support    | ✅     |
| Paper     | [GitHub](https://github.com/PaperMC/Paper.git)      | Plugin support | ✅     |
| PurPur    | [GitHub](https://github.com/PurpurMC/Purpur.git)    | Plugin support | ✅     |