# The_Gate-V3.0

A simple Rewrite of the Gate plugin

Paper & Spigot 26.3 releases - current version **3.4.0mc26.3** (`-ppr` / `-spig`)

## New in 3.4.0

- **Generator inside the DHD** (Paper): put a Redstone Generator in the dial menu's generator slot and it
  powers just that gate.
- **ZPM dialing** (Paper, Redstone Generator 1.5.0): a gate powered by a ZPM can dial any gate, on any
  network, for at most 500 energy. Only the dialing gate needs one.
- **Solid event horizon** (Paper, with Aetherius Core): an animated water surface instead of glass panes.
- **Fixed** long server freezes on servers without Geyser.

## New in 3.3.0

### Redstone Generator power (optional, Paper)
When the **RedstoneGenerator** plugin is installed, gates run on its energy:

| What | Rule |
|---|---|
| Who needs power | Only the **dialing** gate - a running generator must cover it |
| Dialing cost (same world) | 20 + 1 energy per 50 blocks of distance |
| Dialing cost (other world / other server) | 150 / 300 |
| Open wormhole | +2 energy per second on the dialing gate's generator |
| Generator stops | the wormhole closes at both ends |

**Iris switch**: link a gate's **DHD** to a generator (continuous link, then a control link from a
lever, button, plate or observer) - switch **ON = iris closed**, OFF = open. Using the iris from the
DHD menu or a correct IDC code moves the switch to match. If the generator stops, the iris opens.

Everything is in `config.yml` under `RedstoneGenerator:` (on/off, costs, load, messages).

### DHD menu skin (Paper)
The dial menu can use a background from your resource pack (`GuiSkin.DHD` in `config.yml`,
`assets/thegate/font/gui.json` + `assets/thegate/items/blank.json` in the pack). Players without
the pack see missing-character boxes - set `GuiSkin.DHD.Enabled: false` if you don't push the pack.

### DHD layout
The bottom symbol row is now **Quick dial · e · Iris · f · Clear dial**.

See [CHANGES.md](CHANGES.md) for details.

## Building

Edit `$BaseVersion` in `apply-my-settings.ps1`, run `.\apply-my-settings.ps1`, then
`.\build-variant.ps1` (see `Build-commands.txt`). Jars end up in `dist-paper\target\` and
`dist-spigot\target\`.

https://github.com/Kuwago87/The_Gate-V3.0/releases

 ----------------------
 original Plugin:
 
Author: EndMy5uffering

The_Gate (minecraft 1.15 to 1.21.1 )

Public repository for the Minecraft Spigot plugin The_Gate

https://github.com/Badading/The_Gate/

You can contact us here:

Discord: https://discord.gg/w5FmUb6DrH

Spigot: https://www.spigotmc.org/resources/the-gate.70247/

------------------------------
The_Gate-V3.0 (minecraft 26.3)

Modrinth: https://modrinth.com/plugin/the-gate (placeHolder)

You can contact me here: https://github.com/Kuwago87/The_Gate-V3.0/issues

# Checkout my other Minecraft project:

Energy Force Field (a Paper Plugin)

https://github.com/Kuwago87/Energy-Force-Field
