<img src="icon.png" alt="NPC Examine Popup icon" width="48" height="48" align="right">

# NPC Examine Popup

Right-click a monster and choose **Examine** to see its max hit, weaknesses and drop table in a compact RuneLite popup. The usual Examine message still appears in chat. Examine a supported loot chest to open its loot table directly.

## In-game interface

### Yama · Drops

See Oathplate and other uniques with their quantities and color-coded drop rates. Hover over a reference marker to read the Wiki note.

[![Yama Drops tab showing Oathplate and other uniques](docs/screenshots/yama-drops.png)](docs/screenshots/yama-drops.png)

### Yama · Full NPC image

[![Yama's full figure in the Examine popup](docs/screenshots/yama-npc-expanded.png)](docs/screenshots/yama-npc-expanded.png)

### Abyssal demon · Overview

See maximum hitpoints, max hit, attack styles and weaknesses alongside featured drops such as the Abyssal whip and clue scrolls.

[![Abyssal demon Overview tab showing combat details and main drops](docs/screenshots/abyssal-demon-overview.png)](docs/screenshots/abyssal-demon-overview.png)

### Nechryael · Defence

Compare melee, magic and ranged defences and check poison, venom, cannon and thrall immunities.

[![Nechryael Defence tab showing defence bonuses and immunities](docs/screenshots/nechryael-defence.png)](docs/screenshots/nechryael-defence.png)

The previews were rendered by the plugin using data from the Old School RuneScape Wiki.

## Using the popup

- **Overview** shows max hit, attack styles, weaknesses and featured drops. Champion scrolls come first, followed by clue scrolls, curated drops, Wiki uniques and Collection Log items. Clue rates are always visible in Overview and clue drops are exempt from the main drop limit. If there are no other highlights, Overview shows up to three drops ranked by listed GE value alongside any clues.
- **Drops** shows the full table with item icons, quantities and rates. A gold star marks members-only loot and a skull marks Wilderness drops. Hover over a badge or annotated value for details.
- **Attack** groups combat levels, attack bonuses and behaviour. **Defence** groups defence bonuses and immunities. **More** shows monster details, Slayer information and the link to the source article.

Hold **Alt** and drag the popup to move it. Drag the lower-right corner to resize it, scroll with the wheel or scrollbar, and click **×** to close. Fixed mode starts at 282 × 218 pixels and Resizable mode at 384 × 310 pixels. Each mode remembers its own size during the plugin session.

The **WIKI** button opens the source article. When an NPC portrait is available, clicking it opens the full image. Clicking the image returns to the previous tab and scroll position.

Open the cog next to **NPC Examine Popup** to adjust font size, item and combat icons, the HP bar, Overview fields, featured drop limits, rates and badges. RuneLite stores these settings per profile and applies them immediately to an open popup.

## Data and privacy

The popup opens for combat NPCs and for chests or coffers with a loot table on the Wiki. Ordinary NPCs and objects keep the standard Examine interaction.

When you Examine an NPC or chest, the plugin sends its in-game name, ID and entity type to the Old School RuneScape Wiki. It requests article content through the MediaWiki API, with the standard article as a fallback. It loads the NPC artwork when available and fetches item images as rows are shown. Successful lookups are cached for up to an hour during the session.

The plugin uses the NPC ID to match the Wiki's combat and drop data to the examined variant. It omits ambiguous combat stats and labels unmatched numbered tables as **Possible drops**. Section names and reference markers identify location, encounter or other drop conditions.

## Run locally

Install JDK 17 for Gradle. The plugin targets Java 11. From this directory on Windows:

```powershell
.\gradlew.bat build
.\gradlew.bat run
```

Sign in to the development client and examine a combat NPC. **NPC Examine Popup** is enabled by default on a fresh profile. The JAR is built in `build/libs`. The build checks Wiki parsing, variant handling, the popup tabs, resizing, scroll position and hot reload.

### Reload during development

Start the client once with `.\dev-client.cmd`. Run `.\gradlew.bat reloadPlugin` in a second PowerShell after changes. RuneLite stays open and logged in while the plugin reloads. A successful reload closes any open popup and resets its session cache. Changes to the reload launcher itself require a client restart.

## Credits and license

Inspired by [Better Monster Examine](https://runelite.net/plugin-hub/show/better-monster-examine).

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

Monster data, drop tables and item images are attributed to the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/) and its contributors. See the [Wiki license](https://oldschool.runescape.wiki/w/RuneScape:Copyrights). The Plugin Hub icon uses the Wiki's [Goblin render](https://oldschool.runescape.wiki/w/File:Goblin.png) with sprites for [coins](https://oldschool.runescape.wiki/w/File:Coins_5.png), [goblin mail](https://oldschool.runescape.wiki/w/File:Goblin_mail.png) and the [Goblin champion scroll](https://oldschool.runescape.wiki/w/File:Goblin_champion_scroll.png).

The plugin code uses the [BSD 2-Clause license](LICENSE).
