# TickList

Client-side Fabric mod for Minecraft 26.3: checklists with scheduled resets, and real-time reminders.

## Install
1. Install Fabric Loader 0.20.1 or newer for Minecraft 26.3.
2. Put `ticklist-1.0.0.jar` in your `mods` folder.
3. In game, press **K** (change it under Options > Controls > Key Binds > TickList).

## On-screen boxes
- Press **Pin** on a reminder (or set "On screen: yes" when editing) to keep its countdown visible during play (up to 8).
- Type `/ticklist` to drag and resize the pinned box and the pop-up. `/ticklist reset` restores the defaults.
- `/ticklist` is a client command: it is not sent to the server.

## Dependencies
- Fabric Loader 0.20.1+
- Java 25
- Fabric API modules (bundled inside the jar, nothing extra to download): api-base, key-mapping-api-v1, command-api-v2,
  lifecycle-events-v1, screen-api-v1, rendering-v1, resource-loader-v1, transitive-access-wideners-v1

## Behaviour
- The mod sends no packets. Data is stored locally in `config/ticklist.json`.
- Resets and reminders use your computer's clock. Ones that come due while the game is closed apply at next launch.

## Build
`./gradlew build` (JDK 25); the jar is in `build/libs/`.
