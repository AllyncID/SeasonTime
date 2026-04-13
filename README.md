# Season-Time

Season-Time is a lightweight Minecraft plugin for tracking season runtime per server on Paper and Folia. It lets you manage multiple server timers, format elapsed time for placeholders, and update everything with simple admin commands.

## Features

- Supports Paper and Folia 1.21.11
- Tracks season time per configured server
- Add, remove, reset, list, and set server timers in-game
- PlaceholderAPI support for season duration placeholders
- Config-driven messages, help text, and time formats
- Legacy command and permission compatibility for older setups

## Requirements

- Java 21
- Paper or Folia 1.21.11
- PlaceholderAPI (optional, only needed for placeholders)

## Installation

1. Build the plugin with Maven or download the compiled jar.
2. Place `season-time-1.0-SNAPSHOT.jar` in your server `plugins` folder.
3. Start the server once to generate the default configuration.
4. Edit `plugins/Season-Time/config.yml` if needed.
5. Use `/seasontime reload` after making changes.

## Commands

| Command | Description |
| --- | --- |
| `/seasontime` | Shows the help menu |
| `/seasontime list` | Shows all registered servers |
| `/seasontime addserver <server>` | Adds a new server entry |
| `/seasontime removeserver <server>` | Removes a server entry |
| `/seasontime reset <server>` | Resets a server timer to the current time |
| `/seasontime set <server> <time>` | Sets a timer as if the season started earlier |
| `/seasontime reload` | Reloads the plugin configuration |

### Command Aliases

- `/season-time`
- `/season`
- `/st`
- `/hiveseason`
- `/hs`

## Permissions

| Permission | Description |
| --- | --- |
| `seasontime.admin` | Allows full admin access to Season-Time |
| `hiveseason.admin` | Legacy permission alias that maps to `seasontime.admin` |

## Time Format Input

You can combine time units in a single value:

- `mo` = months
- `d` = days
- `h` = hours
- `m` = minutes
- `s` = seconds

Examples:

- `1mo`
- `7d12h`
- `2h30m`
- `1mo2d5h30m`

## Placeholders

Season-Time registers both new and legacy PlaceholderAPI identifiers:

- `%seasontime_survival%`
- `%seasontime_skyblock%`
- `%hiveseason_survival%`

If a server does not exist, the configured `unknown-server` message is returned. If a season has not started yet, the configured `not-started` message is returned.

## Configuration

Default example:

```yml
servers:
  survival:
    start-time: 0
  skyblock:
    start-time: 0

formats:
  with-months: "%months% Months, %days% Days"
  days-only: "%days% Days, %hours% Hours"
```

### Config Sections

- `servers`: Stores the tracked server names and their `start-time`
- `formats`: Controls how elapsed time is displayed
- `messages`: Controls command feedback and placeholder fallback text
- `help`: Controls the in-game help header and lines
- `logs`: Controls plugin console log messages

## Building

```bash
mvn clean package
```

The compiled jar will be generated in the `target` directory.

## Compatibility Notes

- `plugin.yml` includes `folia-supported: true`
- The plugin uses Paper API `1.21.11-R0.1-SNAPSHOT`
- Existing legacy `seasons` config entries are migrated to `servers`

## Author

Allync

## License

This project is licensed under the MIT License. See the [LICENSE](LICENSE) file for details.
