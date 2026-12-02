# Changelog

What changed in **Propwash: Washdown**.

## [0.1.3]

### Fixed
- **Dirt and particles behind the jet.** While spraying, dirt, drops and other see-through things behind the water jet
  were not drawn, so a clean stripe showed through the stream. The jet now draws after them and no longer hides them.

## [0.1.2]

### Changed
- **FPV camera centered above the lance.** The camera now sits in the middle of the spray box front, right above and
  ahead of the lance pivot, tilted 18° down. The lance comes from the bottom middle of the picture and the pivot stays
  out of view.

## [0.1.1]

### Changed
- **FPV camera behind the lance.** The FPV camera of the WD-4 now sits on the spray box behind the lance pivot, tilted
  14° down. In the goggles you see the lance, and it moves with the angle you set, from +20° to −40°.
- **Visible water jet.** The jet is drawn as a stream from the nozzle to the wall, as a flat fan with the fan nozzles
  and as a white stream with foam. You can follow it in FPV and when you fly by line of sight, also from far away.
- Spray and splash drops stay visible beyond 32 blocks and grow a little with distance (not with particles set to
  Minimal).

### Fixed
- In FPV the lance was hidden, so the water seemed to come out of nowhere.
- Flying by line of sight, the water was hard to see or not visible at all.

## [0.1.0] - First release

### New
- Creative add-on for Propwash FPV 0.6.0 (Minecraft 26.3, Fabric and NeoForge) to train pilots of cleaning drones.
  Creative only: no recipes, no loot. Everything is in its own creative tab.
- **WD-4 cleaning quad** of the Matrice class: 0.895 m diagonal, four 21" props, 8.3 kg with the spray kit, a spray box
  below and a 0.8 m lance in front that tilts by servo from +20° to −40°. Every drone gets its own ID "WD-4 #n".
- **Flight modes like the real thing:** P (GPS holds position and height and fights recoil and hose pull up to its tilt
  limit) and A (holds height only and drifts). Tall walls can shadow the GPS; losing it switches to A until the sky is
  clear again. Obstacle sensing on all four sides brakes at the brake distance. Wind with gusts, ground effect below
  3 m and wall effect close to the facade. No return to home: the failsafe holds position and then lands slowly.
- **Controls like Propwash:** bind a Propwash remote by right-clicking the WD-4 with it, then fly with your radio or the
  keyboard. FPV with Propwash goggles, otherwise line of sight.
- **Water:** a high-pressure pump block with a tank and a hose of 20 links that lies on blocks, sags, pulls on the drone
  and stops it at full length. Spray OFF, NORMAL and HIGH, foam on top, four nozzles (rotary, point, fan 25° and 40°).
  The simulated jet loses pressure with height and hose length, is bent by wind and rotor downwash, and its hits on
  the real block shapes are checked by the server.
- **Recoil you have to hold:** the WD-4 can hold about 34 N level. The pump defaults to 70 bar, so NORMAL pushes with
  about 27.5 N; HIGH is right at the limit. Too much pressure pushes the drone away from the wall (`TILT LIMIT`), and
  from about 62 N it tips.
- **Six kinds of dirt** as data on block faces (dirt, soot, moss, algae, limescale, rust), 4 × 4 cells per face, drawn
  on the real block shape, also on panes, stairs and slabs. Each kind cleans its own way: dirt with water, soot with a
  lot of water, moss with pressure or foam, algae, limescale and rust only with foam, dwell time and a rinse.
  Loosened dirt runs down onto the cells below.
- **Dirt cannon** to shoot dirt clumps at walls (kind, size and amount in its settings).
- **Look-at readout:** look at a dirty face to see each kind with a bar and how to clean it, and how far the foam has
  soaked in (dwelling, ready, drying).
- **Highlight dirt** with `I`: every dirty cell within 64 blocks lights up for 5 s, solid where you see it and hatched
  behind walls. Shift + `I` switches between white, red, green and blue.
- **Training jobs:** mark an area with the job marker (a frame shows it in the world), snapshot the dirt, then fly it
  against the clock. The server scores coverage, time, water, distance to the wall and drift, with deductions for wall
  contact, crashes, switching the spray stage close to the wall, A mode and hose loops under the props. Leaderboard
  (top 10) per job and a CSV report per player. Reset brings the snapshot back.
- **OSD** with status, flight values, battery and remaining flight time, distance, water line, job line and warnings.
  Move every element and switch it on or off in the **Washdown** tab of the Propwash settings (K).
- **World rules** in their own section: cleaning speed (−5 to +5, 0 is realistic, +4 by default), water limit, hose
  length, soft start, runoff, sensor false alarms, GPS shadow, wind speed, wall effect, brake distance, target coverage
  and job time limit. Presets for realistic, training and arcade.
