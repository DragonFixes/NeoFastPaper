> **Note:** This file was written specifically for Claude (Claude Code), so
> some wording may not fit other agents exactly — e.g. Claude-specific tool
> names, skills, or features. Interpret those in terms of your own equivalents.
>
> The master copy of the global rules these instructions build on lives at
> `{USER HOME}/.claude/CLAUDE.md` (e.g. `C:\Users\<user>\.claude\CLAUDE.md`).
> Read it as well; rules there apply unless this file overrides them.

# NeoFastPaper (26.3 branch)

NeoFastPaper (forked from Youer) is a NeoForge server with Paper, Purpur and CraftBukkit merged in. On
this branch the Gradle project for the server is `:neoforge`
(`projects/youer`), built with JDK 25.

## Editing Minecraft sources

`projects/youer/src` is generated from `patches/` and is not tracked. Edit
the source there, then regenerate the patches, then build:

```powershell
.\gradlew.bat :neoforge:genPatches --offline
.\gradlew.bat :neoforge:youerJar --no-configuration-cache   # the configuration cache fails this build
```

Run `.\gradlew.bat setup` first on a fresh checkout. Commit the changed
`patches/**` files, not `projects/youer/src`. The server jar lands in
`projects/youer/build/libs/neofastpaper-26.3-<commit>-server.jar`. The `<commit>`
is the commit HEAD was on when Gradle configured, so it can look out of date.
Pick the newest file by modification time.
`youerJar` is finalized by `deployYouerJar`, which also copies that jar to
`deploy\` at the repo root (git-ignored) and removes older
`neofastpaper-*-server.jar` (and old `youer-*-server.jar`) files there, so `deploy\` always holds just the newest
build.

## Bundled spark

The spark profiler shipped as `data/spark-paper.jar` (loaded by
`io.papermc.paper.SparksFly`) is built from the local spark fork at
`C:\Development\Java\Fixes\Spark` when that checkout exists (Gradle
`includeBuild` in `settings.gradle`). Point elsewhere with
`-Pyouer.sparkDir=<path>`; without a checkout the published
`me.lucko:spark-paper` from `projects/youer/build.gradle` is used.

## Mod compatibility

Most mod crashes come from a mixin whose target a Paper or CraftBukkit patch
changed: a removed or renamed method, a changed signature, an anonymous class
that got renumbered, a call moved into a lambda, or a field whose type changed.
Fix these in NeoFastPaper by putting back the vanilla shape. Route Paper's extra
state through a thread-local or a field, and declare the vanilla member first,
because name-only mixin selectors match the first one. Check the result with
`javap -c` on `projects/youer/build/classes` before booting.

## Testing

**Do not test changes manually unless the user asks for a test in that
request.** No test-server boots, console checks or test players by default:
after a change, regenerate the patches, build the jar, commit, and stop. Say
the change is untested and offer to test it. The steps below apply only when
a test is asked for.

When asked, test on the test modpack. Booting to `Done` is not enough.

1. Copy `mods` and `config` from the CurseForge instance
   `{USERPROFILE}\curseforge\minecraft\Instances\M+E 4Ever (NF) (SRV) (T)`
   into a throwaway server folder. Never run the server from the instance
   itself.
2. Remove `mods\StreamlineCore\modules\StreamlineDiscord-*.jar` and
   `mods\StreamlineCore\module-resources\streamline-discord` from the copy.
   They hold a live Discord bot token. Never open those files.
3. Copy in the newest server jar, accept the EULA, and start it with JDK 25.
4. **Skip player tests unless the user asks for one.** Do not run a test
   player (headless client) unless the user specifically asks for a player
   test in that request. Console-only boots and console commands are the
   default. When the user does ask, follow the rest of this step.
   **When asked: have a test player connect and do stuff while testing.** Walk and fly
   around to load new chunks, break and place blocks, open containers, and
   use a nether portal. Disconnect and reconnect. Many crashes only happen
   when a player joins or plays. A LimitedChunks crash on the first world
   tick after a join was missed by boots that only reached `Done`.
   The test player can be a headless NeoForge client: HeadlessMC
   (`launch --offline -lwjgl --server=localhost:<port> neoforge 26.3`) plus
   the `hmc-specifics` mod, driven from its console (`/command`, `key w
   --duration 3000`, `render`, `disconnect`, `connect`). Keep its game
   folder separate and strip the Discord module there too. **Mute it:** set
   every `soundCategory_*` to `0.0` in its `options.txt` before each launch.
5. Let it run for a few minutes, then `stop` from the console and check
   `logs\latest.log` and `crash-reports\` for errors, not just the exit code.

Check spark with `spark tps`. Do not run `spark health` or `spark profiler`
during tests: they upload a public report to spark.lucko.me.
