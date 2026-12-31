# Azarloo Seed Cracker (Fabric, Minecraft 1.21.11)

Works out the world seed from the structures you find, in singleplayer or on a server.
Client-side only. Many servers ban seed crackers, so check the rules before using it on one.

## 1. Build the .jar (once)

**Windows**
1. Install **Java 21 (JDK)** from https://adoptium.net (tick "Set JAVA_HOME" in the installer).
2. Unzip this folder and double-click `build-windows.bat`. The first build downloads Minecraft
   and takes several minutes.
3. The mod is `build/libs/azarloo-seed-cracker-1.0.0.jar`.

**Mac / Linux:** run `sh gradlew build`.

**No Java on your PC:** upload this folder to a GitHub repository (include the hidden `.github`
folder), open the **Actions** tab, and download the finished artifact.

## 2. Install

1. Install Fabric Loader for 1.21.11 from https://fabricmc.net/use
2. Put **Fabric API** (for 1.21.11) and the Azarloo jar in your `mods` folder.

## 3. Use

Press **K** (or type `/azarloo`) to open the window.

1. Explore the Overworld. Desert pyramids and buried treasure are **found automatically**
   when their chunks load near you (not if the TNT or chest has been removed).
2. For jungle temples, swamp huts, igloos and ocean monuments: stand in the **middle** of the
   structure, pick its type in the window, press **Add**.
3. When "Still needed" says ready, press **Crack seed**. You can close the window and keep
   playing; the time left shows in the top-left corner.

**How many structures?** At least 4 temples, pyramids, huts or igloos (monuments and buried
treasure count for a bit less, so mix them in). 5 or 6 is much faster than 4. At least three of
your entries must be desert pyramids, jungle temples, swamp huts or igloos.

**How long?** Seconds to a few minutes on a normal PC. Weak sets of data can take longer: the
window shows the estimate before you start, and you can press Stop.

## Commands

| Command | Does |
|---|---|
| `/azarloo` | open the window |
| `/azarloo add <type>` | add the structure you are standing in |
| `/azarloo addchunk <type> <chunkX> <chunkZ>` | advanced: add by start chunk (all overworld types) |
| `/azarloo list`, `remove <number>`, `clear` | manage saved structures |
| `/azarloo crack`, `stop` | start or stop |
| `/azarloo auto` | auto-find on or off |

To test it, make a singleplayer world, use `/locate structure minecraft:desert_pyramid`, fly
there, and compare the result with `/seed`.

## If it cannot find the seed

- One entry is wrong: check `/azarloo list` and remove it.
- The server uses custom structure seeds (a Paper/Spigot option) or an anti-seed-cracker
  plugin. Then this method will not work there.
