# Advancements to Quests (`advquests`)

**English** | [Português](README.pt-BR.md)

<p align="center">
  <img src="icon.png" alt="Advancements to Quests" width="128" height="128">
</p>

A **Minecraft Forge 1.20.1** mod that converts every advancement registered in the modpack (vanilla and modded) into **FTB Quests** chapters, so progress can be tracked from the FTB Quests interface.

| | |
|---|---|
| Mod ID | `advquests` |
| Version | `1.0.0` |
| Loader | Forge 47.x (`1.20.1`) |
| Required dependency | FTB Quests `2001.4+` |
| License | [LGPL-3.0](LICENSE.txt) |
| Author | Droiderbr |

## Requirements

**To play / run a server**

- Minecraft **1.20.1**
- Forge **47.x**
- [FTB Quests](https://www.curseforge.com/minecraft/mc-mods/ftb-quests-forge) (and its usual dependencies: FTB Library, FTB Teams, Architectury)

**To develop / build**

- JDK **17**
- Git + Gradle Wrapper (`./gradlew`; no global Gradle install needed)

## Project structure

```
advancements-to-quests/
├── icon.png                     # Repository / README icon
├── build.gradle                 # ForgeGradle build + FTB runtime deps
├── gradle.properties            # MC/Forge/mod and FTB versions
├── settings.gradle
├── src/main/java/net/advquests/
│   ├── AdvQuests.java           # Mod entry point, events and /advquests command
│   ├── client/                  # Advancements screen redirect
│   ├── config/                  # Reads config/advquests.json
│   ├── generator/               # Generates chapters, tasks and rewards
│   ├── snbt/                    # FTB Quests SNBT reading/writing
│   └── sync/                    # Advancement ↔ item quest sync
└── src/main/resources/
    ├── icon.png                 # Mod menu logo (mods.toml logoFile)
    ├── META-INF/mods.toml
    ├── advquests_default_config.json
    └── assets/advquests/lang/   # en_us, pt_br
```

There is no HTTP API and no environment variables: configuration is the JSON file described below.

## Installation (player / server)

1. Put the jar in `mods/` (client and/or server).
2. Make sure FTB Quests is installed on the same side where the mod should generate/sync quests.
3. On the first server start, the mod creates `config/advquests.json` and generates `config/ftbquests/quests/` before FTB Quests loads.
4. Optional on the client: with `replace_advancements_screen`, the advancements button/key opens FTB Quests (on a dedicated server, the **client** config applies).

## Development

```bash
# Dependencies and dev runs (Forge MDK)
./gradlew genIntellijRuns   # or genEclipseRuns

# Test client / server (FTB is added as runtimeOnly)
./gradlew runClient
./gradlew runServer

# Production artifact
./gradlew build
# → build/libs/advquests-1.0.0.jar
```

The mod **does not compile against FTB Quests**: it only generates `.snbt` files. The FTB deps in `build.gradle` are `runtimeOnly`, for testing with `runClient` / `runServer`.

SNBT format matches FTB Quests **2001.4.22** (1.20.1).

## How it works

- On `ServerStartingEvent`, the mod reads the advancements and writes to `config/ftbquests/quests/` **before** FTB Quests loads (it reads on `ServerStartedEvent`).
- **Each advancement tab** becomes a **chapter** (title, description and icon of the root advancement).
- **Each advancement with a display** becomes a **quest** (an `advancement` task, or item tasks when applicable).
  - Titles/descriptions as translatable JSON (in the player's language).
  - Position and dependencies follow the original tree.
  - Shape/size by frame type (task, goal, challenge).
  - Hidden advancements: only appear after being completed (configurable).
  - Self-granted advancements (`minecraft:tick` trigger, or location/inventory with no conditions, such as mod tab roots granted when joining the world) complete **without** the "quest completed" notification (`silence_auto_advancements`).
- **Deterministic IDs** (hash of the advancement ID + `advquests` tag): regenerating does not wipe progress.
- **Manual FTB Quests content is never touched** (only entries tagged by the mod).
- Chapters from mods removed from the pack are deleted automatically.

## Configuration: `config/advquests.json`

Created on first run; supports `//` and `/* */` comments (Gson lenient JSON). Bundled template: `src/main/resources/advquests_default_config.json`.

No environment variables or `.env` — only this JSON on disk.

The most important part is the **groups**: each tab goes into the group whose `match` matches the root advancement ID. If patterns from different groups match the same tab, the **most specific** wins (exact ID > tab reference > wildcard with `:` > namespace); on a tie, the group listed first wins.

```json
"groups": [
  { "id": "magic", "title": "Magic", "icon": "minecraft:enchanted_book",
    "match": ["ars_nouveau", "botania", "irons_spellbooks"] }
]
```

Accepted patterns (`match` and `exclude`):

- `"botania"` — whole namespace (`botania:*`)
- `"minecraft:story/*"` — wildcard (`*` / `?`)
- `"botania:main"` — **tab reference**: matches the root `botania:main/root` (useful when a mod has several tabs)
- `"create:root"` — exact ID of the root advancement/advancement

Tabs with no match go to `default_group` (`null` = no group).

Example: the whole mod in the Tech group, but one of its tabs in Magic (group order does not matter):

```json
"groups": [
  { "id": "tech",  "match": ["somemod"] },
  { "id": "magic", "match": ["somemod:arcane"] }
]
```

To discover tabs and their references, use `/advquests tabs` (or `/advquests tabs <modid>`) in game: it lists each tab with its reference (click to copy), its title and the group it falls into with the current config.

| Option | Summary |
|---|---|
| `enabled` / `regenerate_on_start` | Enables the mod / regenerates on server start |
| `keep_manual_positions` | Keeps positions edited in the FTB editor |
| `replace_advancements_screen` | Client: button/key opens FTB Quests |
| `vanilla_screen_with_shift` | Client: Shift opens the vanilla screen |
| `progression_mode` | `flexible` / `linear` / `default` |
| `show_rewards` / `max_reward_items` | Shows the advancement's rewards (without duplicating them) |
| `item_display` / `max_item_tasks` | Item tasks vs advancement task |
| `hidden_advancements` | `invisible` / `visible` / `skip` |
| `layout` / `max_column_size` | `compact` (children in a grid, default) or `vanilla`; max quests per column |
| `spacing_x` / `spacing_y` | Scale of the computed positions |
| `shapes` / `sizes` | Shape and size per frame (`task` / `goal` / `challenge`) |
| `exclude` | Globs of ignored advancements/tabs |
| `groups` / `default_group` | Chapter organization |

## Rewards

With `"show_rewards": true`, the quest shows XP, loot table items and unlocked recipes.

**Rewards are never duplicated:** they use the `custom` type + `no_toast` (display only). The vanilla advancement is still what actually grants the reward.

Random loot lists possible items up to `max_reward_items`. `function` rewards (commands) are not listed.

## Obtain/craft item quests

With `"item_display": "requirements"` (default), item criteria become FTB Quests **item tasks** (not consumed; clicking opens JEI/REI/EMI).

| Criterion | Tasks |
|---|---|
| One item | 1 required |
| All of several | 1 required per item |
| One of several / tags | 1 **optional** per item (any one completes it) |
| `recipe_crafted` | Resulting item + `only_from_crafting` |
| `count` | Task quantity |

When the player earns the advancement, the mod completes the quest (`/ftbquests change_progress`). Already-synced progress is stored in `<world>/advquests_synced.json`.

An advancement task is kept when the criterion can't be represented with items (NBT, durability, enchantments, eating/using, killing/exploring, ALL/ANY mixes, above `max_item_tasks`). With `"item_display": "off"`, everything uses advancement tasks.

## Commands (permission level ≥ 2)

| Command | Effect |
|---|---|
| `/advquests regenerate` | Regenerates from the config and runs `/ftbquests reload` |
| `/advquests regenerate reset_layout` | Same, discarding manual positions |
| `/advquests tabs [modid]` | Lists advancement tabs, their reference for `match`/`exclude` and each one's group |

## Runtime files (server)

| Path | Purpose |
|---|---|
| `config/advquests.json` | Mod config |
| `config/ftbquests/quests/` | Generated chapters/quests (`.snbt`) |
| `<world>/advquests_synced.json` | Quest IDs already synced per player |

## Security / production

- No API keys, tokens or sensitive URLs in the code.
- No `.env`: configuration only via JSON on disk.
- Logs: `info`/`error`/`warn` for lifecycle and failures; `debug` only for optional loot tables.
