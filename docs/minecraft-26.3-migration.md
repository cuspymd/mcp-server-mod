# Minecraft 26.3 Migration Notes

## Summary

This branch ports `mcp-server-mod` from Minecraft `26.2` to Minecraft `26.3`, both on Mojang official/unobfuscated names. No Yarn/mapping changes were involved, and no Java source changes were required.

## Key build changes

| Property | 26.2 | 26.3 |
| --- | --- | --- |
| Minecraft (`minecraft_version`) | `26.2` | `26.3` |
| Fabric Loader (`loader_version`) | `0.19.3` | `0.20.1` |
| Fabric API (`fabric_api_version`) | `0.154.1+26.2` | `0.169.0+26.3` |
| Mod version (`mod_version`) | `1.3.0+mc26.2` | `1.3.0+mc26.3` |
| Loom (`loom_version`) | `1.17-SNAPSHOT` | `1.17-SNAPSHOT` (unchanged; resolved to `1.17.21`) |
| Gradle wrapper | `9.5.1` | `9.5.1` (unchanged) |

`fabric.mod.json` dependency ranges:

- `depends.fabricloader`: `>=0.19.3` -> `>=0.20.1`
- `depends.minecraft`: `~26.2` -> `~26.3`

README and CLAUDE.md version references were updated to match.

## Source compatibility review

The two areas most likely to break on a Minecraft update were checked against the 26.3 client jar with `javap -p`:

### Chat capture mixin (`ChatMessageCaptureMixin`)

The mixin injects at `HEAD` of

```
ChatComponent.addMessage(Component, MessageSignature, GuiMessageSource, GuiMessageTag)V
```

In 26.3 this method still exists with the same descriptor. It is `private`, which Mixin handles without changes. All public entry points still funnel through it:

- `addClientSystemMessage(Component)` -> `addMessage(..., GuiMessageTag.systemSinglePlayer())`
- `addServerSystemMessage(Component)` -> `addMessage(..., GuiMessageTag.systemSinglePlayer())`
- `addPlayerMessage(Component, MessageSignature, GuiMessageTag)` -> `addMessage(...)`

`GuiMessageSource` still has `PLAYER`, `SYSTEM_SERVER` and `SYSTEM_CLIENT`. `GuiMessageTag.system()`, `systemSinglePlayer()` and `chatError()` still exist, so `classifySource` compiles unchanged.

### Screenshots (`ScreenshotUtils`)

- `GameRenderer.mainRenderTarget()` (introduced in 26.2) is unchanged.
- `Screenshot.takeScreenshot(RenderTarget, Consumer<NativeImage>)` is unchanged. 26.3 also has an overload, `takeScreenshot(RenderTarget, int, Consumer<NativeImage>)`, which the mod does not use.

## Validation performed

Run with OpenJDK 25.0.5:

```bash
./gradlew clean check --console=plain   # compileJava, compileClientJava, test: BUILD SUCCESSFUL
./gradlew runServer --console=plain
```

`runServer` loaded `Minecraft 26.3 with Fabric Loader 0.20.1`, Fabric API `0.169.0+26.3` and `mcp-server-mod 1.3.0+mc26.3`, and logged `MCP Server Mod initialized` / `Initializing Minecraft MCP Dedicated Server`. The server then stopped at the expected EULA prompt, which only happens in the dev environment.

Mixin targets are only resolved at runtime when the client mixin config is applied, so compile success alone does not prove the chat mixin applies. The `javap` check above was done to cover that gap.

### Client runtime check (`runClient`, headless)

The dev client was run in the cloud container under Xvfb with Mesa software rendering:

```bash
# packages: xvfb, mesa-vulkan-drivers (lavapipe); XDG_RUNTIME_DIR set to a private dir
xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX" ./gradlew runClient
```

- **Render backend:** the client fell back to **Vulkan** (`llvmpipe`, Mesa 25.2.8). OpenGL could not start under Xvfb (`Failed to create window for OpenGL context: Couldn't find matching GLX visual`), although `glxinfo` reports a working llvmpipe OpenGL 4.5 core context. This is a limitation of the headless setup, not of the mod; the OpenGL path still needs a check on a real display.
- **World:** a new singleplayer world (Allow Commands: ON) was created through the UI with `xdotool`. `--quickPlaySingleplayer` only opens worlds that already exist.
- **No mixin warnings or errors** were logged for `mcp-server-mod`.

MCP calls made over HTTP (`POST http://localhost:8080/mcp`):

| Call | Result |
| --- | --- |
| `initialize`, `tools/list` | OK; tools: `execute_commands`, `get_player_info`, `get_blocks_in_area`, `take_screenshot` |
| `execute_commands` (`say`, `time set day`, `setblock … gold_block`, `setblock … not_a_block`) | All chat captured: player chat `[Player248] …`, system feedback, and the error plus its `<--[HERE]` line. `setblock` -> `applied`, invalid block -> `rejected_by_game` |
| `get_player_info` | OK (position, rotation, health, dimension, time) |
| `get_blocks_in_area` | OK; returned the placed `minecraft:gold_block` |
| `take_screenshot` | OK on the Vulkan backend; 854x480 PNG of the in-game view |

### Existing issue found (not a 26.3 regression)

`time set day` was reported as `status: "unknown"`. `CommandOutcomeAnalyzer` looks for the success text `set the time`, but the time command now uses clocks and time markers and prints `Set %s to time marker %s` (or `Set %s to %s tick(s)` for numbers). The 26.2 client's `en_us.json` already has these strings, so this predates 26.3 and was left unchanged in this port. The success markers also don't cover `gamemode` (`Set own game mode to …`), `effect` (`Applied effect …`) or `enchant` (`Applied enchantment …`).

## Follow-up

- Re-test `take_screenshot` with the OpenGL backend on a real display.
- Fix the `CommandOutcomeAnalyzer` success markers for `time`, `gamemode`, `effect` and `enchant` in a separate change.
