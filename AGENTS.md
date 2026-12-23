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
.\gradlew.bat :neoforge:youerJar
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

## Loader and publishing

`neofastpaper-loader/` is `neofastpaperloader.jar`, a standalone Gradle build
(Java 8 bytecode) that downloads NeoFastPaper builds from api.drak.gg and
launches them; see its README. It is a copy of FastPaper's `fastpaper-loader/`
(`C:\Development\Java\ServerSoftware\FastPaper`). Product details live in
`Brand.java`; the other classes match FastPaper's apart from the package
(`gg.drak.neofastpaper.loader`) and the main class name (`NeoFastPaperLoader`).
Tenet's `tenet-loader/` (`C:\Development\Java\ServerSoftware\Tenet`) is a third
copy. Port loader fixes between the three by copying those files.

Helper scripts in `scripts\` are a `.ps1` (all logic) with a `.bat` launcher:

| Script | What it does |
|---|---|
| `build-loader` | Builds and tests `neofastpaper-loader`, copies the jar to `deploy\loader\` |
| `publish-jar` | Uploads a jar to `api.drak.gg` (`POST /api/v1/software/<project>/builds`); token from `DRAKGG_API_TOKEN` (process env, else the stored user/machine value), never printed |
| `publish-server` | `publish-jar` for the server: newest `deploy\neofastpaper-*-server.jar` as project `neofastpaper`; `-Build` runs `:neoforge:youerJar` first and labels the build with HEAD |
| `publish-loader` | `publish-jar` for the loader as project `neofastpaper-loader`, labelled with the newest commit under `neofastpaper-loader\`; `-Build` runs `build-loader` first |

```powershell
scripts\build-loader.bat                       # build + test into deploy\loader\
scripts\build-loader.bat -Version 1.1.0 -SkipTests

scripts\publish-server.bat -DryRun             # jar, SHA-256 and fields that would be sent
scripts\publish-server.bat -Build -Force       # youerJar, then publish as the next stable build
scripts\publish-server.bat -Channel beta -Changes "..."
scripts\publish-loader.bat -DryRun
scripts\publish-loader.bat -Build -Force       # build-loader, then publish
```

Without `-Build`, `publish-server` takes the commit from the jar name, which is
where HEAD was when Gradle configured and can be stale (see above). Prefer
`-Build`, or pass `-Commit`.

Jars over 90 MiB (or any with `-Direct`) skip the multipart upload: Cloudflare in front of api.drak.gg refuses bodies over 100 MB, so `publish-jar` reserves the build (`POST /api/v1/software/<project>/uploads`), PUTs the jar to the signed bucket URL it returns, then calls `.../complete`, where the API hashes the object before publishing. That path requires the master API key in `DRAKGG_API_TOKEN`.

Publishing needs a WAPIC API key with `panel.software.publish` in
`DRAKGG_API_TOKEN`. Never read or print it; ask the user to set it when it is
missing. Published loaders are served at
`https://api.drak.gg/v1/software/server/neofastpaper/loader/latest`. The API
lives in `C:\Development\DrakGG\DrakGGUtils`
(`apps/wapic/src/routes/software.routes.ts`).

### Push and publish automatically

The user has pre-authorized pushing and publishing in this repo. This overrides
the global "do NOT push unless explicitly asked" rule. Once a task's changes are
committed, finish without asking:

1. **Push** the current branch to `origin`: `git push origin HEAD`. Do this for
   every task that made commits, including docs-only ones. Never push to
   `upstream` or `fork`, and never force-push without explicit permission. If
   the push is rejected, stop and report it; do not publish.
2. **Publish** what changed, once per task, after its last commit:
   - Server jar contents changed (`patches/`, `src/`, `coremods/`,
     `youerlauncher/`, Gradle files or dependency versions):
     `scripts\publish-server.bat -Build -Force -Changes "<one-line summary>"`.
   - `neofastpaper-loader/` changed: `scripts\publish-loader.bat -Build -Force`.
   - Only docs, scripts, CI or other files outside the jars changed: publish
     nothing.

Publish from a clean working tree only, so the build matches the pushed commit.
Publish to `stable` unless the user names another channel: servers using the
loader install it on their next start. Never publish when the build or its tests
fail, or when the user says a change is unfinished or should be held back. If
publishing fails, report the error instead of retrying blindly, since a retry
can create a duplicate build. Say in the final reply what was pushed, which
build was published, and whether it was tested.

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

When patching for a specific mod, keep in mind that mods which only make sense
on plain NeoForge can be auto-removed instead: optimizers or fixes that
duplicate what Paper already does (Lithium, C2ME, ScalableLux, ServerCore), or
debug tools for code Paper replaced. Add the mod's class to `MOD_BLACKLIST` in
`youerlauncher/src/main/java/com/mohistmc/launcher/youer/feature/AutoDeleteMods.java`
with a reason; the launcher moves matching jars to `delete/mods/` on start.
Patch NeoFastPaper when the mod adds content or behaviour players would miss.
A mod can also switch off parts of another mod declaratively, as the
`ferritecore:disabled_options` entry in `src/main/templates/neoforge.mods.toml`
does for FerriteCore's FastMap.

## Testing

**Do not test changes manually unless the user asks for a test in that
request.** No test-server boots, console checks or test players by default:
after a change, regenerate the patches, build the jar, commit, then push and
publish (see "Push and publish automatically"), and stop. Say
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
