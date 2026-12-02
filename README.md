<p align="center"><img src=".github/listing/banner.png" alt="Propwash: Washdown"></p>

Version **0.1.2** · Author: lardtom · License: see [License](#license).

**Clean a facade with a drone before you do it for real.** Washdown is a creative add-on for Propwash FPV that turns
Minecraft into a training ground for pilots of cleaning drones: a Matrice-class quad with a spray lance, a pump on the
ground, a hose that pulls, recoil you have to hold and six kinds of dirt that each come off their own way.

<p align="center"><img src=".github/listing/gif-spray.gif" alt="The WD-4 slides along a dirty wall and sprays a clean strip into it, the hose runs down to the pump"></p>

<p align="center"><a href="https://modrinth.com/mod/propwash-fpv"><img src=".github/listing/card-requires-propwash.png" alt="Requires Propwash FPV 0.6.0"></a></p>

<p align="center"><img src=".github/listing/header-server.png" alt="Public server"></p>

<p align="center"><img src=".github/listing/server-banner.png" alt="Public server mc.propwashfpv.com: join with Fabric or NeoForge"></p>

Play Propwash with others on our public server **`mc.propwashfpv.com`**. Since Propwash 0.6.0 you can join with
**Fabric or NeoForge**. Washdown itself is made for your own creative worlds.

<p align="center"><img src=".github/listing/header-wd4.png" alt="The WD-4"></p>

- **A real cleaning quad.** 0.895 m diagonal, four 21″ props, 8.3 kg with the spray kit, a spray box below and a 0.8 m lance in front that tilts by servo from +20° to −40°.
- **Flight modes like the real thing.** P holds position and height with GPS and fights recoil and hose pull up to its tilt limit. A holds height only and drifts. Tall walls can shadow the GPS, and then the drone falls back to A.
- **Obstacle sensing on four sides** brakes at the brake distance. Wind with gusts, ground effect and the pull of the facade are simulated. There is no return to home: the failsafe holds position and lands slowly.
- **Fly it like any Propwash drone.** Bind a Propwash remote, fly with your radio or the keyboard, in FPV with Propwash goggles or by line of sight. The FPV camera sits on the front of the spray box right above the lance, so in the goggles the lance comes from the middle and shows every angle you set.

<p align="center"><img src=".github/listing/header-water.png" alt="Water and recoil"></p>

- **Pump, tank and hose.** Place the pump, connect the hose to the drone and lift off. The hose lies on blocks, sags, pulls on the drone and stops it at full length.
- **A simulated jet.** Spray NORMAL or HIGH, add foam, pick one of four nozzles. The jet loses pressure with height and hose length and gets bent by wind and the rotor downwash. You see the stream from the nozzle to the wall, in the goggles and from the ground.
- **Recoil you have to hold.** The WD-4 holds about 34 N level. The pump starts at 70 bar, so NORMAL pushes with about 27.5 N. Turn it up and the drone gets pushed off the wall (`TILT LIMIT`), and at about 62 N it tips.

<p align="center"><img src=".github/listing/gif-fpv.gif" alt="In the goggles: the lance in view, the OSD shows mode, GPS, water line, distance and flight values while the jet cleans the wall"></p>

<p align="center"><img src=".github/listing/header-dirt.png" alt="Six kinds of dirt"></p>

- **Dirt, soot, moss, algae, limescale and rust**, painted onto the real block shapes, also on panes, stairs and slabs. A dirt cannon shoots fresh clumps at any wall.
- **Every kind comes off its own way.** Dirt goes with water, soot needs a lot of it, moss wants pressure or foam. Algae, limescale and rust only come off with foam, dwell time and a rinse, just like on a real job.
- **Loosened dirt runs down** onto the cells below it.

<p align="center"><img src=".github/listing/gif-foam.gif" alt="Foam goes onto an algae wall, dwells, and the rinse washes foam and algae off"></p>

<p align="center"><img src=".github/listing/header-find.png" alt="Find every spot"></p>

- **Look-at readout.** Look at a face to see how much of each kind is left, how to clean it, and how far the foam has soaked in.
- **Highlight dirt** with `I`: every dirty cell within 64 blocks lights up for 5 seconds, solid where you see it and hatched behind walls. Shift + `I` picks white, red, green or blue.

<p align="center"><img src=".github/listing/gif-highlight.gif" alt="Pressing I lights up every dirty spot on the wall and, hatched, the dirt on a wall behind it"></p>

<p align="center"><img src=".github/listing/header-training.png" alt="Training jobs"></p>

- **Mark a job** with the job marker. A frame shows the area in the world, and the dirt in it is saved as a snapshot.
- **Fly it against the clock.** The server scores coverage, time, water, distance to the wall and drift, and takes points off for wall contact, crashes, switching the spray stage close to the wall, A mode and hose loops under the props.
- **Leaderboard and report.** Top 10 per job, a CSV report per player, and a reset brings the dirt back for the next pilot.

<p align="center"><img src=".github/listing/header-rules.png" alt="World rules"></p>

- **Cleaning speed** from −5 to +5: 0 is realistic, the default +4 is training speed.
- Water limit, hose length, soft start, runoff, sensor false alarms, GPS shadow, wind, wall effect, brake distance, target coverage and job time limit, in their own section of the world rules, with presets for realistic, training and arcade.
- **Your OSD, your layout.** Move every OSD element and switch it on or off in the **Washdown** tab of the Propwash settings (K).

<p align="center"><img src=".github/listing/header-get-started.png" alt="Get started"></p>

1. Put Washdown next to **Propwash FPV 0.6.0** into the `mods` folder (Fabric or NeoForge) and open a creative world.
2. Take the WD-4, the pump, a Propwash remote and Propwash goggles from the creative tabs, and the dirt cannon if you want fresh dirt.
3. Place the pump and the WD-4 within hose reach. Right-click the drone with the remote to bind it, then use the pump and press **Connect**.
4. Fly as usual. Spray with `]`, HIGH with `=`, foam with `'`, tilt the lance with `-` and `[`, switch the camera with `V`.

<p align="center"><img src=".github/listing/header-compatibility.png" alt="Compatibility"></p>

- Minecraft 26.3 · Fabric (Loader 0.19.5+, Fabric API) or NeoForge 26.3 · Java 25
- [Propwash FPV](https://modrinth.com/mod/propwash-fpv) **0.6.0** exactly. Washdown 0.1.2 uses a part of Propwash that is not public API yet, so it does not load with 0.6.1.
- Creative only: no recipes and no loot.
- English and German

<p align="center"><img src=".github/listing/header-community.png" alt="Community"></p>

<p align="center">

[![Discord](.github/listing/button-discord.png)](https://discord.gg/bNhkSXYSgZ) [![Website](.github/listing/button-website.png)](https://propwashfpv.com) [![Support on Ko-fi](.github/listing/button-kofi.png)](https://ko-fi.com/propwashfpv)

</p>

Questions or a clip of your cleanest facade? Join the Discord or read the docs on the website. Propwash and its add-ons
are free; if you enjoy them, you can support the project on [Ko-fi](https://ko-fi.com/propwashfpv). Thank you!

## Build

Propwash FPV 0.6.0 must be in the local Maven repository first (in the Propwash repository:
`./gradlew publishToMavenLocal`); the version is `propwash_version` in `gradle.properties`. JDK 25.

```
./gradlew build
```

`build` compiles Fabric and NeoForge and runs the JUnit tests. Changes for players are in [`CHANGELOG.md`](CHANGELOG.md).

## License

Code under PolyForm Shield 1.0.0 with additional permissions ([`LICENSE`](LICENSE)), documentation under MIT
([`LICENSE-MIT`](LICENSE-MIT)), see [`NOTICE`](NOTICE). The namespace `propwash` belongs to Propwash; this add-on uses
`washdown`.

Made by lardtom. NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
