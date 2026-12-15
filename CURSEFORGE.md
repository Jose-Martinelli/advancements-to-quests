# Advancements to Quests

**Turn every advancement in your modpack into FTB Quests — automatically.**

Advancements to Quests reads all advancements registered in the game (vanilla and from any mod) and generates matching FTB Quests chapters, so players can track their whole progression from a single, organized quest book.

## Features

- **One chapter per advancement tab**, with the title, description and icon of the tab's root advancement.
- **One quest per advancement**, keeping the original tree: dependencies, frame type (task / goal / challenge) and hidden advancements.
- **Translated text**: titles and descriptions follow each player's language.
- **Item tasks**: "obtain/craft X" advancements become FTB Quests item tasks (not consumed; click to open JEI/REI/EMI). Anything that can't be represented as items falls back to an advancement task.
- **Reward preview**: shows XP, loot table items and unlocked recipes — display only, no duplicated rewards.
- **Safe regeneration**: deterministic IDs keep player progress; quests you created by hand are never touched.
- **Groups**: sort chapters into chapter groups (Magic, Tech, ...) by mod, tab or advancement ID with simple wildcards.
- **Compact layout**: leaf advancements are arranged in a grid instead of huge single columns.
- **Optional**: the advancements key/button can open FTB Quests instead (Shift opens the vanilla screen).

## Requirements

- Minecraft **1.20.1**, Forge **47.x**
- **FTB Quests 2001.4+** (with FTB Library, FTB Teams and Architectury)

Server-side mod: clients without it can still join. Install it on the client too if you want the advancement screen redirect.

## Setup

1. Drop the jar into `mods/`.
2. Start the server/world: `config/advquests.json` is created and the quests are generated into `config/ftbquests/quests/`.
3. Edit the config (groups, layout, item tasks, rewards, hidden advancements...) and run `/advquests regenerate`.

## Commands (op level 2)

| Command | Effect |
|---|---|
| `/advquests regenerate` | Regenerate from the config and reload FTB Quests |
| `/advquests regenerate reset_layout` | Same, discarding manual positions |
| `/advquests tabs [modid]` | List advancement tabs, their reference for `match`/`exclude` and their group |

## License

LGPL-3.0 — source code and full documentation on [GitHub](https://github.com/Jose-Martinelli/advancements-to-quests).
