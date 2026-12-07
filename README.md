# NPC Examine Popup

A standalone RuneLite plugin. Examine opens a compact, non-modal popup while RuneLite still processes the usual chat message.

Created using intellectual property belonging to Jagex Limited under the terms of Jagex's Fan Content Policy. This content is not endorsed by or affiliated with Jagex.

The Plugin Hub icon uses the [Goblin render](https://oldschool.runescape.wiki/w/File:Goblin.png) and item sprites for [coins](https://oldschool.runescape.wiki/w/File:Coins_5.png), [goblin mail](https://oldschool.runescape.wiki/w/File:Goblin_mail.png) and the [Goblin champion scroll](https://oldschool.runescape.wiki/w/File:Goblin_champion_scroll.png) from the Old School RuneScape Wiki. The BSD license covers the plugin code.

The header displays the monster's maximum hitpoints from the Old School RuneScape Wiki in a health bar. Hover over annotated values and drop cells to read their Wiki footnotes.

The popup opens for combat NPCs and for chests or coffers with a loot table on the Wiki. Ordinary NPCs and objects keep the standard Examine interaction. Loot chests open directly to **Drops**.

## Implementation plan

1. Capture the NPC definition ID and combat level from the native Examine event.
2. Resolve OSRS Wiki articles by NPC ID. Fetch HTML in the background, cache successful results for the session, and use the exact NPC ID to select the infobox when available.
3. Implement the Overview, Drops, Attack, Defence and More tabs. Keep the wiki's quantities, odds and named sections. Highlight a short list of featured drops for Overview.
4. Verify wiki parsing, variant handling and rendering with representative fixtures, then check live Examine and wiki connectivity in a RuneLite development client.

## Run locally

Install JDK 17 for Gradle. The plugin targets Java 11. From this directory on Windows:

```powershell
.\gradlew.bat build
.\gradlew.bat run
```

The Gradle run task starts a client with the plugin loaded directly. For hot reload, use the separate launcher below.

In the development client, sign in, enable **NPC Examine Popup**, and right-click a monster and choose **Examine**. The build output is located in `build/libs`. The plugin is loaded by the development launcher.

## Reload during development

Start the client once with `.\dev-client.cmd`. Use a second PowerShell in this directory to run `.\gradlew.bat reloadPlugin` after each change. The build publishes the new jar, and the launcher reloads only NPC Examine Popup within about a second. If compilation fails, the running plugin stays in place. If the replacement fails to start, the loader restores the previous plugin when possible and retries the same build. Check the client log for the successful reload message or the underlying error.

RuneLite stays open and logged in. Any open NPC popup closes and the plugin's session cache starts fresh after a successful reload. Changes to the reload launcher itself still require a client restart.

## Data and verification

The **More** tab links to the source article. Drop sections from the same article can contain different locations, encounter modes or conditions. Section names and reference markers remain visible so these rows can be checked against the source. When an article has several combat profiles and the exact variant cannot be identified, the popup omits the ambiguous combat stats.

Numbered drop tables without an exact variant match are labelled as possible drops. The Overview separates these entries from its main drops and shows the Wiki's documented attack styles as reference text.

When you Examine an NPC or chest, the plugin sends its in-game name, ID and entity type to the Old School RuneScape Wiki. It requests the article content through the MediaWiki API, with the standard article as a fallback, and requests item images as drop rows are displayed. Successful lookups are cached for up to an hour during the session.

Overview shows Champion scrolls first, then clue scrolls and scroll boxes, curated drops, Wiki uniques and Collection Log items from the NPC's own drop table. Clue drops always include their listed rates and are exempt from the main drop limit. If there are no other highlights, Overview shows up to three drops ranked by the Wiki's listed GE value alongside any clues.

A gold star marks members-only loot identified by the Wiki. Wilderness drops have a separate skull, and each badge has its own tooltip.

Open the cog next to **NPC Examine Popup** in RuneLite's plugin list to customize the popup. **Appearance** controls text size, item icons and their size, combat icons, the HP bar and combat level. **Overview** controls individual combat fields and the number and quantities of main drops. **Drop tables** controls quantities, rates, rarity colors and badges. RuneLite saves these settings per profile and applies changes immediately to an open popup.

Click **Overview**, **Drops**, **Attack**, **Defence** or **More** directly in the popup. Scroll the full drop table with the wheel or scrollbar, and click **x** to close. Hold **Alt** and drag the popup to move it. Drag the lower-right corner to resize it. Fixed mode starts at 282 x 218 pixels and Resizable mode at 384 x 310 pixels. Each mode remembers its own size during the plugin session.

Attack groups the NPC's combat levels, attack bonuses and behaviour. Defence groups melee, magic and ranged defences and lists the Wiki's immunities. A dash indicates missing data.

The checks cover resizing, the five tabs, Wiki parameters and switchable variants, a simulated Examine event with asynchronous Wiki responses, the session cache, and the close button. The live Wiki page structure was inspected in a browser. The development client still needs an in-game check with a live Wiki request.

The plugin code uses the [BSD 2-Clause license](LICENSE). Monster data and drop tables are attributed to the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/) and its contributors. See the [wiki license](https://oldschool.runescape.wiki/w/RuneScape:Copyrights).
