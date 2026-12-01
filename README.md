# Team Nicknames

A client-side Fabric mod that shows your own nicknames in place of player names, on your screen only.
If `dr4nkalt1` pings, you see **girlscout pinged**.

It works with the CosmicSky official modpack's pings and with CosmicPings, without touching either mod.
It swaps names at the moment text is drawn, and by default it **only changes pings**:

- the name label above a ping beam, drawn by the CosmicSky modpack (`com.example.mymod.modules.pings`)
- text CosmicPings draws itself, if you use that mod instead

Everything else keeps the real name: chat, nametags above heads, holograms, the tab list, and the scoreboard
(including the CosmicSky modpack's own scoreboard).
Set `"pingsOnly": false` in the config to swap names everywhere instead.

Nothing is sent to the server, and other mods still see the real names, so CosmicPings' own logic keeps working.
Enemies never see your nicknames. They only see `dr4nkalt1`, `dr4nkalt2`, and so on.

## Setting nicknames

The team's nicknames are built in. The first time the mod runs, it creates `config/teamnicknames.json`
with the full list (the same as `teamnicknames.example.json`), so a fresh install works with no setup.
If you already have that file, it is kept as it is. Delete it and restart to get the built-in list.

**In game** (this needs Fabric API installed. It is a client command and is never sent to the server):

```
/nicks add dr4nkalt1 girlscout
/nicks remove dr4nkalt1
/nicks list
/nicks toggle      # quickly switch back to real names
/nicks reload
```

**Or edit the file** `.minecraft/config/teamnicknames.json` (on Lunar, use the Lunar profile's `config` folder):

```json
{
  "enabled": true,
  "format": "{nick}",
  "pingsOnly": true,
  "pingMods": ["cosmicpings"],
  "pingClassPrefixes": ["com.example.mymod.modules.pings."],
  "pingChatKeywords": [],
  "nicknames": {
    "dr4nkalt1": "girlscout",
    "dr4nkalt2": "boyscout"
  }
}
```

The file reloads by itself within about 1 second of being saved, so you don't need to restart.
To give the whole team the same names, share this one file and have everyone drop it into their config folder.

`format` sets how a swapped name is shown. `{nick}` is the nickname and `{name}` is the real name.
For example, `"{nick} ({name})"` shows `girlscout (dr4nkalt1)`, which is handy while you're setting things up.

`pingsOnly` limits swapping to pings (default `true`).
`pingClassPrefixes` lists the code packages that draw pings; the default covers the CosmicSky modpack's pings module.
`pingMods` lists exact mod ids whose whole mod counts as a ping mod (default `cosmicpings`). Don't put
`cosmic-official-modpack` here: that mod also draws the scoreboard.
`pingChatKeywords` (empty by default) lists words that make a chat message count as a ping, ignoring capital letters.
The game log shows a `Ping mods found:` line with what was detected.

### Ping colours

`pingColors` gives each player's ping beam and ground box its own colour (CosmicSky modpack pings only).
Use the real name, then a colour name (`light_blue`, `aqua`, `green`, `yellow`, `gold`, `orange`, `pink`,
`purple`, `blue`, `red`, `white`, ...) or a hex code like `#55AAFF`:

```json
"pingColors": {
  "girlscoutalt4": "light_blue",
  "chokeslammer": "#55FF55"
}
```

Players not listed keep the modpack's colour. To colour the name label too, start the nickname with a
colour code, for example `"girlscoutalt4": "§b4ktGabe"`.

Matching ignores capital letters and only matches whole names: `alt1` will not match inside `dr4nkalt1` or `alt12`.

## Download

Get the jar for your Minecraft version from the
[latest release](https://github.com/HarryAndrus/PingNickChanger/releases/latest) (no GitHub account needed)
and put it in your mods folder. On Lunar Client, add it in the Mods tab for that version.
Every push to `main` rebuilds this release automatically.

## Building the jar (no setup needed)

1. Create a new GitHub repository and upload this whole folder, including the `.github` folder.
2. Open the **Actions** tab and wait for the **Build** run to finish (a few minutes).
3. Open the run and download the artifact for your version:
   `team-nicknames-mc1.21.11`, `team-nicknames-mc1.21.8`, or `team-nicknames-mc1.20.4`.
4. Unzip it and put the `.jar` in your mods folder. On Lunar Client, drag it into the Mods tab of
   that version's settings, the same way you installed CosmicPings.

To build locally instead, install JDK 21 and Gradle 9.2+, then run:

```
gradle build -Pminecraft_version=1.21.8 -Pfabric_api_version=0.136.0+1.21.8 -Pjava_version=21
```

The jar ends up in `build/libs/`.

## Known limits

- If a server colours each letter of a name separately, the name is split into pieces and won't match.
  Normal rank-coloured names work fine.
- On 1.20.4, text that a mod draws as a plain string, rather than as a chat component, is not swapped.
  On 1.21.6 and newer, all of it is swapped.
- With `pingsOnly` off, wrapped chat lines are measured with the real name. A very long nickname can make a line run a few pixels wider.
- CosmicPings is closed source, so its text is recognised by which mod is drawing it. If the log says
  `Ping mods found: none`, add CosmicPings' mod id (shown in your mods list) to `pingMods`.
