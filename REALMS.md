# Can Dungeon Crawl run on a Minecraft Realm?

Short answer: **not as it is.** Researched December 2026.

## Why not

Minecraft Java **Realms do not run mods**: no Fabric, no Forge, no plugins. A Java Realm can only
run vanilla Minecraft with:

- an uploaded world (up to 4 GB),
- **data packs** inside that world (no in-game manager; you download the world, add packs, and
  upload it again),
- resource packs, with some limits,
- official minigames, adventure maps and world templates from Mojang's **Realms Content Creator**
  program.

Dungeon Crawl is a Fabric mod: Java code running on the server. A Realm has nowhere to run it.

Clients can still use their own client-side mods (a minimap, shaders) while on a Realm, but that
doesn't help here: the dungeon logic has to run on the server.

## What a "formal Realm" would take

### Option A: rewrite it as a data pack (big job)

To run on a Realm, the game would have to be rebuilt as a vanilla **data pack** (plus a resource
pack). Data packs use command functions that run every tick, JSON for dimensions, loot tables and
advancements, scoreboards and storage for state, `/bossbar` for the timer and, since 1.21.6,
**dialogs** for simple menus.

| Feature | As a data pack |
| --- | --- |
| Collapse timer, boss bars, announcer messages, titles | Yes |
| Loot boxes, loot tables, custom items, achievements (as advancements) | Yes |
| Monsters with custom gear, health and effects | Yes (`/summon` with data) |
| Lives, levels, stats, mana | Yes, with scoreboards, but clunky |
| Spells | Partly: triggered by items or `/trigger`, with simpler effects |
| Random maze floors that get bigger as you go | Hard: limited to structure/jigsaw pieces, nothing like the current generator |
| The click-to-make table windows, locker, shops beyond villager trades | No (dialogs can stand in for some) |
| Save and continue, companions, party management | Very limited |

This would be a **rewrite, not a conversion**: most of the mod is Java logic that has no data-pack
equivalent. Also note that uploading worlds with custom dimensions and some data-pack registries
to Realms has known bugs (Mojang issues REALMS-11950 to REALMS-11953, REALMS-11571).

### Option B: get it listed as official Realms content

Mojang's **Realms Content Creator** program (applications through atlas.minecraft.net) publishes
vetted maps and minigames that every Realms subscriber can pick. It requires a publishing
agreement with Mojang and a review, it must fit the game's E10+ rating, and the submission is a
**vanilla map** (world plus data/resource packs), never a mod. So it needs Option A first. The
Bedrock **Marketplace** partner program is a separate, business-only route (a registered company,
portfolio and approval) for Bedrock add-ons, which would mean yet another rewrite.

## What we recommend instead: an always-on Fabric server

Everything a Realm gives you (a world that's always there, friends join from anywhere, nobody has
to host) also comes from a **Fabric server**, and that runs the mod unchanged.

| Option | Cost | Always on? | Notes |
| --- | --- | --- | --- |
| **Rented Fabric server** (e.g. PebbleHost, Apex, Modrinth Hosting, Crafty) | about $3–15 a month for 4 GB | Yes | Pick "Fabric 26.3", upload the two jars to `mods`, done. Closest to a Realm ($7.99/month) |
| **Home server** on an always-on PC, with **playit.gg** | free (playit.gg free tier) | While that PC is on | No router setup needed with playit.gg |
| **Essential mod** "host world" | free | Only while the host plays | Friends install Essential too |
| **e4mc mod** (Open to LAN, public link) | free | Only while the host plays | Check it has a 26.3 build |
| **Open to LAN** (same house) | free | Only while the host plays | What you can do today |

Only the server needs Dungeon Crawl and Fabric API; players can join with plain Minecraft. See
[README.md](README.md#playing-with-friends) for the setup steps.

## Sources

- Mods on Java Realms (feedback request): https://feedback.minecraft.net/hc/en-us/community/posts/360076023811-mods-for-realms-java
- Data packs on Realms (feedback request): https://feedback.minecraft.net/hc/en-us/community/posts/39297351235597-Add-Edit-Data-Packs-tab-when-editing-world
- Realms upload bugs: https://bugs.mojang.com/browse/REALMS-11950, https://bugs.mojang.com/browse/REALMS-11953, https://bugs.mojang.com/browse/REALMS-11571
- Realms for Java: https://minecraft.net/en-us/realms-for-java
- Realms Content Creator program: https://www.minecraft.net/en-us/realms/content-creator/ and https://atlas.minecraft.net/guidelines
- Marketplace partners: https://www.minecraft.net/en-us/partner
- Dialogs (1.21.6): https://www.minecraft.net/pl-pl/article/minecraft-java-edition-1-21-6
- Hosting: https://playit.gg/, https://essential.gg/wiki/start-hosting, https://modrinth.com/mod/e4mc
