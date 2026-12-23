<div align="center">

# Better-Holograms

**Floating text with colors, gradients and live server stats for NeoForge servers.**

![Minecraft version](https://img.shields.io/badge/minecraft-1.21.1-62B47A)
![Loader](https://img.shields.io/badge/loader-NeoForge-F16436)
![Side](https://img.shields.io/badge/side-server--side-4FACFE)
[![License](https://img.shields.io/badge/license-MIT-lightgrey)](LICENSE)

</div>

Better-Holograms puts floating text in your world: a welcome sign at spawn, a top list or a live player count. You place
holograms in game with `/holo` and write their text in one JSON file.

| | |
|---|---|
| **Minecraft** | 1.21.1 |
| **Loader** | NeoForge 21.1.268 or a newer 21.1.x |
| **Java** | 21 |
| **Side** | Server only. Players do not need to install anything |
| **Required mods** | None |

## Installation

1. Put `betterholograms-neoforge-1.21.1-<version>.jar` in the server's `mods/` folder.
2. Start the server once. This creates `config/betterholograms.json` without any holograms.
3. Join as an operator, stand where you want the text and run `/holo create welcome`.

The new hologram shows its own name. To change the text, edit `config/betterholograms.json` and run `/holo reload`. No
restart is needed.

## Configuration

This is a complete, working `config/betterholograms.json`. Copy it over the existing file if you have no holograms yet,
run `/holo reload`, then stand where you want the text and run `/holo move welcome`.

```json
{
  "serverName": "My Server",
  "holograms": [
    {
      "id": "welcome",
      "dimension": "minecraft:overworld",
      "x": 0.5,
      "y": 100.0,
      "z": 0.5,
      "yaw": 0.0,
      "billboard": "center",
      "scale": 1.0,
      "background": 1073741824,
      "lineWidth": 200,
      "seeThrough": false,
      "shadow": true,
      "lines": [
        "<gradient:#FFD166:#FF9F1C>Welcome to {server_name}</gradient>",
        "<#FFFFFF>Players: <#5CE1E6>{online}/{max_players}",
        "<#FFFFFF>TPS: <#52E57A>{tps}"
      ]
    }
  ]
}
```

**Top level**

| Key | Default | Meaning |
|---|---|---|
| `serverName` | `"Minecraft Server"` | The text shown by `{server_name}` |
| `holograms` | `[]` | The list of holograms. Separate them with commas |

**Each hologram**

| Key | Default | Meaning |
|---|---|---|
| `id` | required | Unique name used in commands: 1 to 64 letters, digits or `_ . + -` |
| `dimension` | required | World to show it in, e.g. `minecraft:overworld` or `minecraft:the_nether` |
| `x`, `z` | required | Center of the text |
| `y` | required | Bottom of the text. Extra lines grow upwards |
| `yaw` | `0` | Direction the text faces: `0` south, `90` west, `180` north, `-90` east. Only used by `fixed` and `horizontal` |
| `billboard` | `"center"` | How the text turns towards players, see below |
| `scale` | `1` | Text size. `2` is twice as large |
| `background` | `1073741824` | Background color as a number, see below |
| `lineWidth` | `200` | Width in pixels before a line wraps. A letter is about 6 pixels |
| `seeThrough` | `false` | `true` shows the text through blocks |
| `shadow` | `true` | Draws a shadow behind the letters |
| `lines` | `[]` | The text, one entry per line |

**`billboard` values**

| Value | Behavior |
|---|---|
| `center` | Always faces the player |
| `vertical` | Turns left and right, but stays upright |
| `horizontal` | Tilts up and down, but keeps its `yaw` |
| `fixed` | Never turns. Readable from the front only |

**`background` values**

| Value | Result |
|---|---|
| `0` | No background |
| `1073741824` | Light black tint (25%) |
| `-2147483648` | Darker black tint (50%) |
| `-16777216` | Solid black |

For another color, convert the hex value `AARRGGBB` (opacity, red, green, blue) to a signed 32-bit decimal number.

The file must be valid JSON. Do not add comments or extra keys, because `/holo create`, `move` and `remove` rewrite the
file. If it contains a mistake, `/holo reload` tells you what is wrong and keeps the current holograms. At startup the
server still starts, but without holograms, and the error is in the log.

### Colors

| Write | Result |
|---|---|
| `<#5CE1E6>text` | Colors the text until the next color tag or the end of the line |
| `<gradient:#FFD166:#FF9F1C>text</gradient>` | Fades from the first color to the second |

Text is white by default. `&` color codes are not supported.

### Placeholders

Placeholders update every 15 seconds.

| Placeholder | Shows | Needs |
|---|---|---|
| `{server_name}` | `serverName` from the config | |
| `{online}`, `{max_players}` | Players online and player limit | |
| `{tps}` | Current TPS | |
| `{top_coins_1}` to `{top_coins_5}` | Richest players | [SimpleEconomy](https://modrinth.com/mod/simple-economies) 2.0.0 |
| `{top_level_1}` to `{top_level_5}` | Highest level players | [Better Leveling](https://github.com/sennecools/Better-Leveling) |
| `{active_event}` | Current event, or the time until the next one | Better-Events |

These mods are optional. Without them, their placeholders show `-`.

### Larger example

[`examples/atm10/betterholograms.json`](examples/atm10/betterholograms.json) is a full spawn setup for an All the Mods 10
server, with a welcome text, a status board and two top lists. Change `serverName`, move every hologram to your own spawn
and remove the commands your server does not have.

## Commands and Permissions

| Command | What it does | From console |
|---|---|---|
| `/holo list` | List all holograms with their position | Yes |
| `/holo reload` | Load the config file again | Yes |
| `/holo create <id>` | Create a hologram at your eye height | No |
| `/holo move <id>` | Move a hologram to your eye height | No |
| `/holo remove <id>` | Delete a hologram. There is no undo | Yes |
| `/holo tp <id>` | Teleport to a hologram | No |

Every command needs operator level 2. Run `/op <player>` in the server console to give someone access. There are no
separate permission nodes. Everyone can see the holograms.

## Troubleshooting

- **A hologram does not show up:** wait 15 seconds after you enter the area, then check its position with `/holo list`.
  An unknown `dimension` gives a warning in the log.
- **Text is missing from one side:** `fixed` text is only visible from the front. Add 180 to `yaw` or use `center`.
- **Text stays behind after you uninstall the mod:** stand near it and run
  `/kill @e[type=minecraft:text_display,tag=betterholograms]`.

## Building

With Java 21, run `./gradlew build`. The JAR ends up in `build/libs/`.

## License

[MIT](LICENSE)
