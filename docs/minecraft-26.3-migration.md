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

## Follow-up

- Run `runClient` in a graphical environment to confirm at runtime that the chat-capture mixin applies and that `take_screenshot` works (including under the Vulkan backend, still pending from 26.2).
