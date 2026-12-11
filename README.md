# zMVisibility

zMVisibility is a Paper server plugin that hides players while they are inside
configured WorldGuard regions.

Players can continue seeing others if they have the corresponding bypass
permissions and opt in with `/zmvisibility see true`. Seeing hidden players is
disabled by default, including for operators.

## Features

- Player hiding by region.
- Global and region-specific bypass permissions.
- Command for opting in or out of hidden-player visibility.
- Packet-level entity hiding, which keeps hidden players in the player list
  and available for chat completion.
- Optional integration with UnlimitedNameTags to hide custom nametags for
  viewers who cannot see the hidden player.
- Customizable messages, titles, and sounds in English or Spanish.
- Configuration reload without restarting the server.
- Update detection when the plugin starts.
- Automated bStats integration.

## Requirements

- Java 21 or later.
- Minecraft 1.20 or later with a compatible Paper server.
- [WorldGuard 7](https://enginehub.org/worldguard/) to define regions.
- [PacketEvents](https://github.com/retrooper/packetevents) 2.15.0 or a compatible version.

WorldGuard and PacketEvents are server dependencies and are not included in
the plugin JAR.

## Installation

1. Build the plugin or download a published JAR.
2. Copy `zMVisibility-1.0.0.jar` to the server's `plugins/` directory.
3. Install WorldGuard and PacketEvents.
4. Restart the server.
5. Edit `plugins/zMVisibility/config.yml`, then run
   `/zmvisibility reload`.

## Configuration

Configure WorldGuard region IDs in `plugins/zMVisibility/config.yml`:

```yaml
regions:
  - "example_spawn"
  - "secret_mining_area"

language: EN
prefix: "<b><gradient:#1295FF:#027FE5:#1295FF>zMVisibility</gradient></b> <dark_gray>|</dark_gray> "

messages:
  enabled: true

title:
  enabled: true
  fade-in: 10
  stay: 40
  fade-out: 10

sounds:
  enabled: true
  enter: ENTITY_EXPERIENCE_ORB_PICKUP
  leave: BLOCK_NOTE_BLOCK_PLING
  volume: 0.7
  pitch: 1.2

debug: false
```

Supported `language` values are `EN` and `ES`. Messages can be customized in:

- `plugins/zMVisibility/Lang/Lang_EN.yml`
- `plugins/zMVisibility/Lang/Lang_ES.yml`

Region names apply in every world. You can edit `config.yml` with a text editor
and reload it with `/zmvisibility reload`.

When WorldGuard regions overlap, the plugin resolves the most specific
applicable region, including regions not listed in `regions:`. The highest
WorldGuard priority wins; ties prefer the deepest parent-child hierarchy and
then the smallest physical region. Hiding is applied only if the selected
region is configured, so entering a more-specific unconfigured region (such
as a pool inside a configured area) restores visibility. Remaining ties prefer
a configured region and use its order in `regions:`. Region-specific bypass
permissions are evaluated only against the selected configured region.

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/zmvisibility help` | Displays the available help. | None |
| `/zmvisibility see [true\|false]` | Checks or changes whether the player can see hidden players (off by default). | Bypass permission |
| `/zmvisibility list` | Lists configured regions. | `zmvisibility.admin` |
| `/zmvisibility reload` | Reloads the configuration and reevaluates connected players. | `zmvisibility.admin` |

## Permissions

| Permission | Description | Default |
| --- | --- | --- |
| `zmvisibility.admin` | Allows configuration reloads, region listing, and plugin administration. | Operators |
| `zmvisibility.bypass.*` | Allows opting in to seeing all hidden players and prevents hiding in every region. | Operators |
| `zmvisibility.bypass.<region-id>` | Allows seeing hidden players and prevents hiding in a specific region. | None |

For example, `zmvisibility.bypass.example_spawn` allows bypassing the
`example_spawn` region. Players with bypass permissions cannot see hidden
players until they enable visibility with `/zmvisibility see true`.

The plugin filters player entity packets without changing Bukkit's player
visibility state. This keeps hidden players in the player list and available
for chat completion. UnlimitedNameTags is integrated through its public
display and nametag-visibility APIs, so existing rows are hidden per viewer
and are not resent while the player is hidden. Other nametag plugins that
render labels as independent entities may still need their own integration.

## Building

Build requirements:

- JDK 21
- Maven

Run this command from the project root:

```bash
mvn clean package
```

The main JAR is generated at:

```text
target/zMVisibility-1.0.0.jar
```

## Known Limitations

- Hiding is applied to player entities in the world, not to names shown in the
  player list.
- WorldGuard is required to resolve configured regions.
- Compatibility with versions newer than those tested cannot be guaranteed
  until verified on the target server.

## License

This project is distributed under the MIT License. See [LICENSE](LICENSE) for
more information.
