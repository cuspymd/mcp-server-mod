# Minecraft 26.4 Migration Notes

## Summary

This branch ports `mcp-server-mod` from Minecraft `26.3` to Minecraft `26.4`, both on Mojang official/unobfuscated names. Unlike 26.3, this update needed a toolchain bump (Loom and Gradle) and one source fix for the reworked server command API. One `execute_commands` outcome marker was also added, because `effect give` changed its feedback text.

## Key build changes

| Property | 26.3 | 26.4 |
| --- | --- | --- |
| Minecraft (`minecraft_version`) | `26.3` | `26.4` |
| Fabric Loader (`loader_version`) | `0.20.1` | `0.20.1` (unchanged) |
| Fabric API (`fabric_api_version`) | `0.169.0+26.3` | `0.169.3+26.4` |
| Mod version (`mod_version`) | `1.3.0+mc26.3` | `1.3.0+mc26.4` |
| Loom (`loom_version`) | `1.17-SNAPSHOT` (1.17.21) | `1.20-SNAPSHOT` (1.20.2) |
| Gradle wrapper | `9.5.1` | `9.9.4` |

`fabric.mod.json`: `depends.minecraft` `~26.3` -> `~26.4`. README and CLAUDE.md version references were updated to match.

### Why Loom and Gradle were bumped

- Loom 1.17 cannot set up 26.4: `Failed to setup Minecraft, java.lang.NumberFormatException: For input string: "3-mojang"`.
- Loom 1.18 and newer need a newer Gradle than 9.5.1. Loom 1.18.4 has no variant for Gradle 9.5.1, 1.19.7 requires Gradle 9.8.0 and 1.20.2 requires Gradle 9.9.0.
- The wrapper was regenerated with `./gradlew wrapper --gradle-version 9.9.4`, which also updated `gradlew`, `gradlew.bat` and `gradle-wrapper.jar`.

## Source changes

### Server command execution (`ServerCommandExecutor`)

26.4 reworked the server command API. `Commands.getDispatcher()` was removed: commands are now parsed through `Commands.parseBox()` with a `ParseContext`, and run with `Commands.performCommand(...)`. The dedicated-server executor called `server.getCommands().getDispatcher().execute(command, source)` and used its return value as the success count.

| 26.3 | 26.4 |
| --- | --- |
| `int n = commands.getDispatcher().execute(command, source)` | `commands.performPrefixedCommand(source.withCallback((success, result) -> ...), command)` |

`performPrefixedCommand` is the vanilla path (`trimOptionalPrefix` -> `parseBox().parse(..., ParseContext.of(source))` -> `performCommand`). Success is now taken from `CommandSourceStack.withCallback(CommandResultCallback)`: `successCount` is the number of results reported with `success == true`. Parse and execution errors are sent to the source by vanilla and end up in the captured messages (previously a parse error surfaced as an exception, `Execution failed: …`).

This also fixes a pre-existing issue. The old code treated the command's int return value > 0 as success, but some successful commands return 0 or less. For example, `weather clear` returns its duration argument, which is -1 when omitted, so it was reported as `failed` with the feedback `Set the weather to clear`. The callback's explicit success flag doesn't have this problem.

### Outcome markers (`CommandOutcomeAnalyzer`, `CommandExecutor`)

26.4 lets `effect give` accept tags, and its success message changed to the counted form, **even for a single effect**:

| 26.3 | 26.4 |
| --- | --- |
| `Applied effect Speed to Player` | `Applied 1 effect(s) to Player` |

Added the success marker `effect(s) to` (and the same check for the `effect` verb). The matching failure text, `Unable to apply %s effect(s) (…)`, is still caught first by `unable to`. Without this, a successful `effect give` would be reported as `unknown` again on 26.4.

Other 26.4 lang changes for the allowed commands only add quotes around arguments (e.g. `Unknown game mode '%s'`). They don't affect the markers.

### Unchanged

- Chat capture mixin: `ChatComponent.addMessage(Component, MessageSignature, GuiMessageSource, GuiMessageTag)V` is unchanged (still private), and `addClientSystemMessage` / `addServerSystemMessage` / `addPlayerMessage` still call it.
- Screenshots: `GameRenderer.mainRenderTarget()` and `Screenshot.takeScreenshot(RenderTarget, Consumer<NativeImage>)` are unchanged.

## Validation performed

Run with OpenJDK 25.0.5:

```bash
./gradlew clean check --console=plain   # 83 tests, 0 failures
./gradlew runServer --console=plain
```

`runServer` loaded `Minecraft 26.4 with Fabric Loader 0.20.1` and `mcp-server-mod 1.3.0+mc26.4`, and logged `MCP Server Mod initialized` / `Initializing Minecraft MCP Dedicated Server` before the server stopped at the expected EULA prompt.

### Client runtime check (`runClient`, headless)

Same setup as for 26.3 (Xvfb + Mesa). One difference on 26.4: the Vulkan backend now skips CPU devices (`Skipping CPU device: llvmpipe …` -> `No Vulkan capable devices`). For the headless test only, the client was started with `-Drenderpearl.vulkan.allowcpudevice=true` (passed via `JAVA_TOOL_OPTIONS`, not added to the build). OpenGL still fails under Xvfb with `Couldn't find matching GLX visual`.

On a new singleplayer world (Allow Commands: ON), with no mixin warnings or errors:

| Call | Result |
| --- | --- |
| `initialize`, `tools/list` | OK; 4 tools |
| `execute_commands` | Chat captured (`[Player429] MCP chat capture test 26.4`, system feedback). `applied`: `time set day` / `time set 1000`, `gamemode creative/survival`, `effect give … speed` (`Applied 1 effect(s) to …`), `setblock`, `fill`, `give`, `enchant`, `weather clear`. `rejected_by_game`: unknown effect (`Can't find element …`), repeated `setblock` (`Could not set the block`) |
| `get_player_info` | OK |
| `get_blocks_in_area` | OK; returned the placed `minecraft:gold_block` |
| `take_screenshot` | OK on Vulkan; 854x480 PNG |

### Dedicated server runtime check (`runServer`)

The dev server was run with `eula=true` set in `run/eula.txt` for the test (reset to `false` afterwards; `run/` is not tracked). With no players online, commands run from the server source at world spawn. The spawn chunk is not loaded on an empty server (`That position is not loaded`), so it was force-loaded first (`forceload add ~ ~` with `validate_safety: false`).

`execute_commands` through `ServerCommandExecutor`:

| Command | Result |
| --- | --- |
| `say …`, `time set day`, `/time set noon` (leading slash), `weather clear`, `weather rain 600`, `setblock … gold_block`, `fill … glass`, `summon minecraft:pig …` | `success`, with game feedback in the summary |
| repeated `setblock` | `failed`: Could not set the block |
| `setblock … minecraft:not_a_block` | `failed`: Unknown block type … |
| `tp @a ~ ~ ~` (no players) | `failed`: No entity was found |

`get_blocks_in_area` returned the placed gold block and glass. No errors were logged by the mod.

## Follow-up

- Re-test `take_screenshot` with the OpenGL backend on a real display.
