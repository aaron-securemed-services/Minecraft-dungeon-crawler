# Skins for Companions

Your companions can look like anything you draw. A companion **fighter** uses a normal Minecraft
player skin (64×64 pixels), so any skin editor works. A companion **cat** uses one of Minecraft's
cat coats.

- [Quick start: use a real player's skin](#quick-start-use-a-real-players-skin)
- [Make your own skin](#make-your-own-skin)
- [Add it with a resource pack](#add-it-with-a-resource-pack)
- [Cat coats](#cat-coats)
- [Adding a skin to the mod itself](#adding-a-skin-to-the-mod-itself)
- [Troubleshooting](#troubleshooting)

First make a companion (see [HOW_TO_PLAY.md](HOW_TO_PLAY.md#companions)):

```
/crawl companion add fighter Sir Bonk
/crawl companion add cat Mittens
```

Then change its look with `/crawl companion skin <name> <skin>`. Use quotes around a name with
spaces: `/crawl companion skin "Sir Bonk" player:Notch`.

| Skin | What you get |
| --- | --- |
| `default` | The built-in crawler look |
| `player:<Minecraft name>` | That player's skin, e.g. `player:Notch` (needs the internet) |
| `texture:<name>` | Your own picture from a resource pack: `assets/dungeoncrawl/textures/entity/companion/<name>.png` |
| `texture:<namespace>:<path>` | Any texture in any pack, e.g. `texture:mypack:entity/hero` |
| `<cat coat>` (cats only) | `tabby`, `black`, `red`, `siamese`, `british_shorthair`, `calico`, `persian`, `ragdoll`, `white`, `jellie`, `all_black` |

## Quick start: use a real player's skin

The quickest way: make a free account skin, or use a friend's. Upload any skin to a Minecraft
account (yours or a spare), then:

```
/crawl companion skin "Sir Bonk" player:YourMinecraftName
```

The skin is looked up online, so it may take a few seconds to appear.

## Make your own skin

![How to make a companion skin](docs/skins/how_to_make_a_skin.png)

1. **Start from the template.** Download [`docs/skins/template.png`](docs/skins/template.png)
   (64×64 pixels). [`docs/skins/template_map.png`](docs/skins/template_map.png) is the same layout
   with every part labelled: head, body, arms and legs, each with an outer "jacket" layer.
2. **Paint it.** Any pixel editor works. Free options:
   - a skin editor website such as **Blockbench** (also a desktop app; choose *Minecraft Skin*),
   - **Pixilart** or **Piskel** in a browser,
   - **Paint** (Windows) or **Preview**/**Pixelmator** (Mac) at high zoom.
   Keep the picture **exactly 64×64**, save it as **PNG**, and leave the empty areas transparent.
3. **Name it** in lowercase with no spaces, for example `knight.png`. The name is what you'll type
   in game.

Players with a Minecraft account can also make a skin in the official launcher's **Skins** tab,
upload it, and use `player:<their name>` instead of a resource pack.

## Add it with a resource pack

A resource pack is a folder (or zip) that adds pictures to the game. There is a ready-made one to
copy: [`docs/skins/example-pack.zip`](docs/skins/example-pack.zip) contains a sample skin called
`knight`.

1. **Get the example pack.** Download `example-pack.zip` and unzip it. Inside you'll find:

   ```
   pack.mcmeta
   assets/dungeoncrawl/textures/entity/companion/knight.png
   ```

2. **Add your skin.** Put your PNG next to `knight.png`, in
   `assets/dungeoncrawl/textures/entity/companion/`. You can have as many as you like.
3. **Install the pack.** In Minecraft: **Options → Resource Packs → Open Pack Folder**. Copy the
   whole folder (the one with `pack.mcmeta` in it) into that window. Back in the game, click the
   arrow on the pack to move it to **Selected**, then **Done**.
4. **Use it in game:**

   ```
   /crawl companion skin "Sir Bonk" texture:knight
   ```

   Use the file name without `.png`.

**Playing with friends:** the pack only changes what *you* see. Everyone who should see the skin
needs the same pack installed (send them the folder as a zip). Without it, they see a plain
default skin. On a dedicated server you can instead set it as the server resource pack, so it
downloads for everyone.

## Cat coats

Cats wear one of Minecraft's cat coats:

```
/crawl companion skin Mittens persian
```

Coats: `tabby`, `black`, `red`, `siamese`, `british_shorthair`, `calico`, `persian`, `ragdoll`,
`white`, `jellie`, `all_black`. `default` goes back to the standard coat.

To give a cat a completely new look, replace one of the coats in a resource pack:
`assets/minecraft/textures/entity/cat/<coat>.png` (look at the game's own cat textures for the
layout). This changes every cat of that coat, not only yours.

## Adding a skin to the mod itself

If you build the mod yourself (see [README.md](README.md#building-from-source)), put the PNG in
`src/main/resources/assets/dungeoncrawl/textures/entity/companion/` and rebuild. It then works for
everyone with the mod, with no resource pack: `texture:<name>`. The default look is
`fighter.png` in the same folder; replace it to change every companion's default.

## Troubleshooting

- **The companion is purple and black, or plain.** The texture wasn't found: check the pack is
  selected, the folder names are exactly as above (all lowercase), the file is a PNG, and you
  typed the name without `.png`.
- **The resource pack says "incompatible".** It was made for a different Minecraft version. Open
  `pack.mcmeta` and set `min_format` and `max_format` to the number the game wants (for 26.3 it's
  97). The game still loads it if you click through the warning.
- **A player skin doesn't show.** The name must be an existing Minecraft account, and the game
  needs the internet to download it.
- **The cat didn't change.** Cat coats must be spelled as in the list above, all lowercase.
