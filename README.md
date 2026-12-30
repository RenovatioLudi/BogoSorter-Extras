# BogoSorter Extras

[![CurseForge downloads](https://cf.way2muchnoise.eu/1908897.svg)](https://www.curseforge.com/minecraft/mc-mods/bogosorter-extras)

Inventory Bogo Sorter for Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2, 26.3
and 26.4 (NeoForge, Fabric). It is a port of
[GTNewHorizons/InventoryBogoSorter](https://github.com/GTNewHorizons/InventoryBogoSorter) at tag `1.3.55-GTNH`, the
version GTNH 2.9.0 ships. Not affiliated with the GTNH team.

## What it does

- Sorting: middle click a slot to sort that part of the screen, either the container or your inventory. On your
  inventory and on storage screens, each part you can sort, apart from the hotbar, has a small sort button and a settings
  button at its top right. Screens like the crafting table and furnace have none. The settings screen holds the sort rules.
  It works on chests, barrels, ender chests, shulker boxes, dispensers, droppers, hoppers, chest minecarts and boats,
  donkey, mule and llama chests and your own inventory. From other mods it covers the storage the original sorts: Iron Chests,
  EnderStorage, AE2's Sky Stone Chest, Draconic Evolution's chest, ProjectE's chest, bag and condensers, Immersive
  Engineering's crates, Forestry's backpacks, naturalist chests and worktable, Cooking for Blockheads' counters and
  fridges, Tinkers' Construct's chests, Mekanism's personal chest and barrel, and HBM's Nuclear Tech Mod's crates and
  safe.
- Shortcuts: move or throw whole stacks, all stacks of one item, or single items (see below). Moving also works on
  other mods' screens, such as backpacks and storage blocks, even where they cannot be sorted.
- A backpack you have open stays where it is.
- Auto refill: when the stack or tool in your hand runs out, the next one from your inventory takes its place. A tool
  about to break is swapped for a fresh one.
- Hotbar column swap: hold Alt, scroll to one of the three slots above the held one, and let go.
- Drop-off: a button in the inventory, or a key, moves items from your inventory into nearby containers that already hold
  the same item. A chat line says how many moved, and each checked container is outlined, green if something went in and
  red if not.
- Pinned slots: Ctrl + middle click a slot of the main inventory to pin it. Sorting, shortcuts, refill and drop-off leave
  pinned slots alone.
- Usage ticker: the held stack, the off-hand stack and worn armour slide in above the hotbar when their count or damage
  changes, with the total you carry. A bow can also show the arrows it would shoot. It is off by default.

ME amounts in tooltips and the AE2 search key are in AE2 QoL, a separate mod.

## Install

Put the jar in `mods/`. The Fabric jars need Fabric API.

Sorting, shortcuts, refill, the column swap, drop-off and pinned slots need the mod on the server as well. The ticker and
the settings screen work without it, and a client without the mod can still join a server that has it. A recipe viewer
that speaks JEI's API (JEI or NEI Rewrite) is optional.

While you type in a text box (the viewer's search, the recipe book's, the creative search, an anvil's name), the sort,
drop-off and settings keys and the shortcuts do nothing. Ctrl+middle click still pins.

## Keys

All of them are under Controls, in the "Inventory Bogo Sorter" category.

| Key | Default |
|---|---|
| Sort Inventory In GUIs | middle click |
| Sort Inventory Outside GUIs | not bound |
| Open Sort Config | not bound |
| Dropoff | not bound |
| Pin Hovered Slot | middle click, with Ctrl |

On Forge and NeoForge the Ctrl for pinning is part of the key binding, so the Controls screen shows and changes it, and
the `pinSlotModifier` setting (CTRL, SHIFT, ALT or NONE) follows it. Fabric bindings cannot hold a modifier, so there the
setting is the only place.
Without the Controlling mod, the shortcut screen has a Pin Hovered Slot row that sets the key and the modifier together.

The shortcuts are changed on their own screen, opened by the "Configure Multi-Keybinds" button on the Controls screen.

| Shortcut | Default |
|---|---|
| Move All Same | left click + left Alt |
| Move All | left click + Space |
| Move Single | left click + left Ctrl (on a Mac, left Command) |
| Move Single To Empty Slot | right click + left Ctrl (on a Mac, left Command) |
| Throw All Same | drop key + left Alt |
| Throw All | drop key + Space |

## Settings

The settings screen is the original's, with its General and Profiles pages. It saves to `config/bogosorter.properties` under
the original's option names, the sort rules to `config/bogosorter/sortRulesConfig.json` and the shortcuts to
`config/bogosorter/keybinds.json`. On Forge and NeoForge the mod list's config button opens a screen with every option;
on Fabric, edit the file. The `material`, `ore_prefix` and `ore_dict` sort rules do nothing, as in the pack.

## Differences from Inventory Bogo Sorter

- On a Mac, Move Single and Move Single To Empty Slot use left Command where the original uses left Ctrl, because Minecraft
  turns Ctrl + left click into a right click there.
- The settings list has no Vending Machine row. The other 1.7.10 mods the original integrates with (Backpack and Adventure
  Backpack, ServerUtilities, Thaumcraft and the like) do not exist here either, so their rules and parts are left out.
- The original's extra sort rules for GregTech, Forestry and ProjectE (ProjectE's sorts by EMC value) are not ported.
- Some of the original's storage has no sorting here: BiblioCraft and Actually Additions no longer have their chests, and
  Tinkers' knapsack is now a tool's own inventory.
- The `color` rule sorts by hue. In the original it has no effect.
- The `block_type` rule compares the item's own block. The original compares a block picked by the item's damage value.
- Move Single on a slot of one of the game's own screens that cannot be sorted, such as a furnace's result, moves one
  item to your inventory. The original does nothing there. A result that can only be taken whole, such as a stonecutter's two
  slabs, is taken: one item moves and the rest stays on your cursor.
- On other mods' screens that cannot be sorted, Move All and Move Single use the screen's own shift-click and clicks, so
  items go where a shift-click would put them. The original's Move All does nothing there, and its Move Single only moves out of
  your inventory.
- A backpack you have open stays in its slot, and so does any other item the open screen is reading from. An ender
  pouch keeps its items in the world, so it moves like any other item.
- Sort Inventory Outside GUIs, pressed on a container screen, sorts your own inventory. The original sorts the container.
- A reset on the shortcut screen is kept when you leave with Escape.
- Shortcuts never take from a slot you could not take from by hand.
- A tool is put away with one use left, because modern tools have one use fewer than their 1.7.10 durability bars.
- The server notices when a stack runs out, so refill covers every way a modern item gets used.
- Holding the drop key already repeats in modern Minecraft, so the original's drop-key repeat is not ported. The setting turns
  vanilla's repeat off.
- The arrow and bow lists use vanilla items. Tipped arrows stand in for Et Futurum's, and spectral arrows and crossbows
  are included.
- Drop-off visits the nearest container first, and skips locked containers and blocks you are not allowed to use (spawn
  protection, world border, claim mods).
- Any block with an item inventory counts as a container for drop-off, including mod containers that only offer item
  handlers.
- The debug logging option and the `/bogosorter reload` and `hand` commands are not ported.

## Building

`tools/build.sh all` builds every version and `tools/build.sh 26.2` builds one. The jars to test land in `dist/dev/`.

License: LGPL-3.0-or-later. The textures and translations come from GTNH's InventoryBogoSorter. The settings screen's
background, button and widget textures come from [ModularUI2](https://github.com/GTNewHorizons/ModularUI2) `2.3.94-1.7.10` (LGPL-3.0).
