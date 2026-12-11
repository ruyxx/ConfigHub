# ConfigHub

One place to browse, search and edit the settings of every mod in a Minecraft 1.7.10 Forge pack, built for
[GT New Horizons](https://www.gtnewhorizons.com/) 2.9.

GTNH has more than 400 config files and over 66,000 settings. ConfigHub reads them all, groups them by mod and lets
you change them in-game without opening a text editor.

![Mod list](docs/mod-list.png)

## Features

- **Opens with Right Shift** in a world (rebindable in Controls).
- **Mods on the left, settings on the right**, grouped by file and category, with each setting's description as a
  tooltip.
- **Global search** across the names, descriptions and categories of all settings of all mods.
- **Editing controls** by type: a toggle for booleans, a text field for numbers and text that checks the type and the
  `[range: min ~ max]` Forge wrote, and a list editor.
- **Reset to default**, using the default Forge stores in each setting's comment.
- **Safe saving**: nothing is written until you press Save. Only the changed lines change, so comments, order and
  line endings stay as they were. The original file is backed up to `confighub-backups/` the first time ConfigHub
  changes it, and files are written atomically, so a crash cannot leave half a file.
- **Applies changes without a restart** for mods that have a config screen in Forge's mod list. Other changes apply
  after restarting the game, and ConfigHub says which ones.

![Global search](docs/search.png)

![Editing a value](docs/edit.png)

![List editor](docs/list-editor.png)

## Installing

1. Download `confighub-<version>.jar` from the [releases](https://github.com/ruyxx/ConfigHub/releases).
2. Put it in your instance's `mods/` folder.
3. Start the game, join a world and press Right Shift.

ConfigHub is client-side only; servers do not need it.

## Building

Requires JDK 17 or newer (the build uses Jabel to compile modern Java syntax to Java 8 bytecode).

```sh
./gradlew build
```

The mod jar is `build/libs/confighub-<version>.jar`. The `-dev` jar is for the development environment only.

To run a development client with the mod loaded:

```sh
./gradlew runClient25
```

## How it works

| Part | Class |
|------|-------|
| Reads Forge's `.cfg` format into categories and typed properties, keeping each property's line numbers | `ForgeConfigParser` |
| Scans `config/` and its subfolders; files in other formats are skipped | `ConfigLoader` |
| Matches files to installed mods by mod id, name and folder | `ConfigGrouper` |
| Searches all settings by every word of the query | `SettingIndex` |
| Checks typed values the way Forge reads them at startup | `ValueCheck` |
| Rewrites only the lines of changed settings; checks the file did not change on disk, backs it up and writes it atomically | `ConfigWriter` |
| Updates the mod's settings in memory and posts Forge's `ConfigChangedEvent` | `LiveApply` |

The config classes are plain Java with no Minecraft dependency and are covered by JUnit 5 tests (`./gradlew test`).

## Limitations

- Only files in Forge's `Configuration` format are shown. JSON, HOCON and some custom formats (for example
  NotEnoughItems') are skipped.
- Settings registered at startup, such as block IDs, recipes and world generation, always need a restart.

## License

[MIT](LICENSE). Built from the [GTNH ExampleMod](https://github.com/GTNewHorizons/ExampleMod1.7.10) template.
