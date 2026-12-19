# Easy Wake: handoff notes

Paste this into a new chat to carry on: *"Continue my Android app Easy Wake. Repo is
BenjurmanConstruction/ass on GitHub. Read HANDOFF.md first."*

## What it is

A free, ad-free Android alarm clock that grew into an "everything" app. I'm not a
coder; Claude writes all of it. The brain gym tests are the engine: they earn
Knowledge Points (KP) that unlock things on a skill tree.

## How builds work

- Pure Java, no AndroidX, no libraries. Package `app.easywake`, minSdk 26, target 34.
  All screens are built in code (only `res/layout/time_picker.xml` is XML).
- GitHub Actions (`.github/workflows/build.yml`) builds on every push to `main`,
  signs with `signing/easywake.jks` (password `easywake`, alias `easywake`) and
  publishes release `vN` with `EasyWake-vN.apk`. Version name is `1.N`.
- Download link: `https://github.com/BenjurmanConstruction/ass/releases/download/vN/EasyWake-vN.apk`
- Install on my Samsung: turn Auto Blocker off, install over the old app, turn it back on.
- Commit with a message ending in `[skip ci]` to push without making a new release.
- Latest release: **v85**.

## Standing rules

- Fun Coupons, Gold and KP are play money only. Never bought or cashed out for real
  money; no real-money gambling version.
- Market features are information only, not financial advice.
- Existing features stay unlocked; only new ones go behind the skill tree.
- Don't copy trademarked games' names or art (Tetris, Peggle, Triple Diamond): make
  original versions under our own names.
- Show the odds/payback for every casino game.
- Keep my email private.

## What's in v21

**Alarms and sleep:** alarms with MP3 or tones, pick a section of a song, fade-in,
vibrate modes, big snooze, wake screen with today's events. Sleep sounds generated
live in stereo with no loop: box fan, white, pink, brown, big floor fan, rain,
airplane cabin, or my own recording (blends the join). Sliders for tone, hum and
rumble. **Real fan** (v21): a real recording (`res/raw/real_fan.ogg`, by unfa on
Freesound; license not yet confirmed, check before any Play Store release) played by
`FanMixer`: split into hum (<400 Hz, phase-matched blends, same in both ears) and air
(random pieces per ear), so it never loops. `RealFan` decodes it. Hum and Tone sliders
work on it (tone 40 = as recorded).

**Look:** 10 accent colors, night dim and red night mode, background studio (draw,
or import a photo and crop, filter, brightness, text, save to gallery).

**Brain gym:** 24 tests (`Games`, `GameActivity`, `GameActivity2`), top-5 boards,
levels, streaks, daily challenge, badges, lessons and a facts vault, Sudoku.
Trivia and Word smarts have Normal/Hard/Expert levels (score 8/10 to unlock the next).
- Trivia: about 1,170 questions. Words: about 1,080.
- Banks: `Bank`–`Bank5` are written by hand; `Bank6` (trivia) and `Bank7` (words)
  are generated from fact tables. `Bank2.trivia()/triviaHard()/triviaExpert()` and
  `vocab()...` join them and remove duplicates.
- Jokes (about 560 in `Jokes`–`Jokes4`) and facts (about 300 in `Facts`–`Facts3`)
  are dealt from a shuffled deck (`Deck`) so nothing repeats until the pile is used.
- Speed math and dot count start easy with a 3-2-1 countdown. Number grid race has
  four races (Classic, Backwards, 6x6, Shuffle).

**Skill tree** (`Tree`, `TreeView`, `TreeActivity`): branches Casino, Market, Wealth,
Life tools, Helper, Sleep, Tables, Arcade.
- Casino: Lucky Sevens slot (3 reels, 1/3/5/7 lines, wild diamond, three jackpots,
  about 95%), Royal Riches (5 reels, 10 lines, free spins, about 92%), free-spins and
  high-roller perks.
- Tables: Blackjack, Texas Hold'em (v26: no-limit, 2-6 players, see below), Video poker
  (about 99.5% with good play), Roulette (single zero, about 97%).
- Arcade: Block Drop (falling blocks; v21: 24 rows, smaller blocks, 1.2 s start speed,
  calmer held buttons), Peg Pop (v22 rework: `PegBits` holds boards and physics; ~100-150 packed
  pegs plus capsule "bricks" joined into ramps the ball rolls down; shaded 3D look; 8 new
  boards; a ball lighting nothing new for 2.5 s pops what it lit).
- **Penny Palace** (v27, inside the Slot Parlor unlock): `PennyActivity`, math in
  `PennyMath` (SlotMath machines 5-8: Jade Dragon Link hold & spin, Fortune Drums pick
  bonus, Thunder Jackpot Wheel, Lucky 7s Jackpot; all have free spins), shared jackpots in
  `JackpotBank` (MINI/MINOR/MAJOR/GRAND progressives + 2 must-hit-by mysteries; saved in
  Prefs `jackpotBank`). Credits: 100 credits = 1 coupon, kept in Prefs `pennyCredits`,
  cashed out as a ticket. Each spin rolls once for a progressive (chance per credit bet);
  machines just present it. ~98% total payback incl. jackpots (4M-spin sims). Owner chose
  progressives only; didn't want pick/wild/collect themes beyond that. Owner wants free
  spins on machines.
- **Texas Hold'em** (v26): `HoldemTable` (pure engine: NL betting, all-ins, side pots;
  tested 25k hands, no chip leaks), `HoldemBot` (8 characters with styles, tilt, and lots
  of trash talk; owner wants them to talk a LOT, especially when winning), `HoldemActivity`
  (lobby with blinds/table size/buy-in, drawn table, bubbles, chat log, raise slider,
  quick-chat replies). Your table stack is saved in Prefs `hemStack` and returned to the
  wallet if the app closes.
- **Slot Parlor** (v23, `ParlorActivity`, `MachineActivity`, `SlotMath`): outside the skill
  tree, one 75 KP unlock (id `parlor` in `treeOwned`), entry at top of Games and tools.
  Five machines, all math in `SlotMath` with frames played back by `MachineView`:
  Blazing Bars (3-reel, 5 lines, 94.2% exact), Thunder Plains (1,024 ways, free spins with
  2x/3x wilds, 93.6%), Coin Vault (243 ways + hold & spin, Mini/Minor/Major/Grand, Grand
  ~1 in 270k, 94.3%), Jackpot Wheel (1 line + wheel, 93.2% exact), Gem Cascade (pay
  anywhere, tumbles, growing free-spin multiplier, 96.1%). Paybacks from 5M-spin sims;
  re-run a sim after any pay change and update the odds text in `MachineActivity`.
  v24: owner found v23 joyless, so all five were retuned for fun (~98-99% payback,
  bonuses 2-3x more often, more wins above the bet) and made interactive: tap reels or
  SPIN to stop early, tap the resting machine to spin, tap to start each bonus, Thunder
  Plains lets you pick free spins (all x1, half x2, a third x3), BIG/MEGA/EPIC WIN
  celebration at 10x/25x/50x, chasing cabinet lights. Owner prefers fun over realism.
- Paper trading **Performance page** (v25, `PerformanceActivity`, math in `PaperPerf`):
  account value over time vs the same money in SPY, scoreboard (realized/unrealized,
  win rate, avg win/loss, best/worst sale, worst dip), holdings with weights and today's
  change, allocation bar. History is rebuilt by undoing trades from current holdings and
  pricing each day at the close. `Book` now stores structured events (`t`, flag `ev`);
  the old 60-line text log is parsed once into events (`Book.readOldLog`). Every trade,
  deposit, reset and open logs an event.
- Market: portfolio, paper trading (1 KP = $10), price alerts (background check
  about every 15 min), economic calendar (Fed, minutes, CPI, PPI, PCE, GDP, jobs
  through Dec 2027, with live numbers from FRED), market Q&A.
- Life tools: weather (Open-Meteo), goals, reminders, recipes, water reminder.
- Helper: safe lookups (Wikipedia and a dictionary).
- Removed: the market news feed (its 40 KP is refunded automatically).

**Helper** (`AssistantActivity`, `Helper2`, `Calc`): keyword matching, not an AI.
Opens with nine topic buttons, and number questions open a small form. It does
alarms, memos, timers, sums, unit conversions, job-site sums (concrete, drywall,
paint, stairs, board feet), tips, dates, dice, market quotes, lookups and app
progress.

**Other:** profile with stats, activity log, 14-day chart and a weekly verdict from
"Scholar" to "Degenerate gambler" (`Stats`, `ProfileActivity`). Game sounds made in
code (`Sfx`), with on / wins only / off. Settings has an internet switch, game sounds,
player name and uninstall.

### 3D casino floor (v28)
- My tools → "Walk the casino (3D)". Free; each game inside still needs its own unlock.
  Landscape, OpenGL ES 2.0, no engine. Files: CasinoArt (all textures, drawn by code through
  a Painter), CasinoWorld (pure Java: room, colliders, game spots, people, punching,
  security, camera), CasinoActivity (GL renderer, joystick, look-drag, Punch/Play buttons,
  speech bubbles, live jackpot board refreshed every 2 s from Prefs "jackpotBank").
- Layout: Penny Palace + live jackpot board (NW wall), penny island with seated regulars,
  Slot Parlor (N wall), classic slots island (Lucky Sevens / Royal Riches), Hold'em table
  with Rusty, Big Tony, Grandma Mae, Chad, Jolene (they trash-talk), blackjack, roulette,
  video poker bar (E wall), cashier cage (SW, opens Wallet). Door/spawn on the south wall.
- Punching: hit someone and they fly back, fall, get up and mouth off; ~30% are "tough" and
  swing back. 3 hits in 60 s sends Security, who walks you out (fade, back to the door).
  Sfx.PUNCH / Sfx.WHOOSH added.
- Blood (v29, user asked): blocky red spray on every hit, splats on the carpet that fade after
  45 s (max 140), bloody nose + shirt stain for 12 s, drips while standing. Still cubes, no gore.
- Preview without a phone: /home/claude/work/casino/Preview.java is a software renderer
  using the same lighting as the shader; it writes PNGs of several views.

### The 3D world, v30: the strip, secrets, lockpicking, contracts
- Files: CasinoWorld (engine: thick walls with doorways, regions with ceilings, zones,
  baked light map, doors NPCs open, cars, suspicion, takedowns, bodies, disguises, pistol,
  actions), CasinoPlaces (every place + chips/notes/loot/hide spots + patrol routes),
  CasinoMissions (4 contracts: counter/Dexter Pike 800, fixer/Nadia Kroll 1000,
  gm/Richard Vance 1200, loan/Vinnie Marrow 1500; payout() and rating()), LockPick (pure
  pin-tumbler logic), CasinoActivity (GL + overlay + LockView + phone dialogs).
- Map (x west-east, z north-south): casino -18..18 x -14..14; back rooms z -24..-14
  (corridor, High Limit room [key card "hlkey" in GM desk], vault 6 pins, security office,
  GM office 4 pins + safe 5 pins); staff door 3 pins at (15.8,-14); back door 5 pins at
  (18,-15.5) to the alley x 18..26; parking lot x -48..-18; strip: sidewalk z 14..18,
  street z 18..26 (crosswalks x -14 and 22), sidewalk 26..30; across: Lucky Pawn (shop:
  5 picks/25 coupons, pistol 750), Midnight Diner (freezer), Starlite Motel room 7 (4 pins),
  empty lot; The Last Call bar x 26..48 z 4..14 (4 pins).
- Saved in Prefs: "casinoFlags" (comma list: door:, loot:, chip:, note:, key:, item:pistol,
  allchips), "lockpicks" (starts 5), "hitDone_<id>" (repeat jobs pay less).
- 12 lucky chips (all 12 = 2,500 coupons once), 9 lore notes, stashes 120..1500 coupons.
- High Limit room machines open MachineActivity with extra "vip" (bets 500..5000).
- Contracts: takedown from behind (targets die, others KO), drag + hide bodies, take
  uniforms (staff/cook = staff zones, security = private zones; vault = nobody), eye meter,
  alarm -> guards chase -> thrown out to the sidewalk. Silent +50%, accident (car/push)
  +25%, -20% per bystander killed.
- Logic tests: /home/claude/work/casino/T2.java (routes loop, silent takedown, hiding,
  alarm, body found, locks, car accident). Previews: Preview.java + Views.java.

### v31: cars, map, jobs screen, stores, bling, fairer lockpicking
- Cars: CasinoWorld.drawCar (SEDAN/SUV/TAXI/PICKUP, rolling hex wheels, headlight pool);
  moving cars array {x, lane, dir, speed, color, spin, type}; parked cars in world.parked.
  Everything past DRAW_FAR (42 m) isn't drawn.
- HUD: coupons pill (+gain flash), Jobs / Bag / Phone buttons, rotating minimap (tap = full
  map with place names, MapView), red target marker or edge arrow + distance, target line
  with place name (CasinoPlaces.placeName / PLACES).
- Doors have `access` (1 staff, 2 security): matching uniform opens them, no pick.
  Picking suspicion: guards 0.9 (<6 m) / 0.4, staff 0.45 (<8 m), civilians 0.3 (<4.5 m);
  decay 0.25/s. Lock screen shows the eye + who's watching, closes on alarm. Tested
  (T5.java): careful player never caught at staff/back/room 7/bar doors; corridor needs a
  staff uniform.
- CasinoShop: items for Threads (tailor, x -6..0 z 30..42), Gold Rush Jewelers (x -48..-40),
  and pawn gear (pro picks never snap, soft-sole shoes = 0.7x suspicion). Owned = flag
  "own:<id>", worn = Prefs "casinoStyle" (comma list per slot). Bling drawn in drawPerson
  (jacket/suit, chain levels, watch, glasses, hats incl. crown, shoes).
- Contracts have `tips`; best rating saved in Prefs "hitBest_<id>".

### v32: weapons, aiming, guards shoot back, practice range
- CasinoWeapons: knife 400, pistol 750 (+silencer 1000), .44 revolver 1200, SMG 4000 (auto),
  pump shotgun 3500 (8 pellets), bolt rifle 6000 (scope fov 16). Owned = "own:<id>"
  (old "item:pistol" maps to own:pistol); in hand = Prefs "casinoWeapon".
- Concealable guns are invisible until you aim; long guns show on your back and add
  suspicion (guards 0.5/s, civilians close 0.15/s) unless in a security uniform. Aiming
  outside the range: guards 1.2/s, others 0.6/s, some panic.
- Aiming: aimCamera() over the right shoulder (slides in front of walls), aimPitch,
  aimLook(); fire() casts real rays: rayWorld (walls/doors/ground), rayPerson (head sphere +
  body cylinder; lying bodies a low box), rangeHit. Health 100 (guards 150); headshot
  multiplier per gun. Tracers, sparks, muzzle flash, hit markers, recoil, bloom.
- heard(loud): gunshots within loud*28 m make civilians flee, guards alarm; silencer = 0.12.
  Once you hit someone with a gun, alarmed guards keep distance and shoot back
  (guardFires); player health regenerates after 5 s; at 0 you're "downed" -> wake up outside,
  contract aborted. One guard downs a still player in ~23 s.
- Bullseye Range (old empty lot, x 34..48 z 30..42): gun counter (spot id "range"), 40 s
  rounds of pop-up targets (12 in 3 rows), body 10 / head 25 / +5 per row; prize score/4
  coupons; best in Prefs "rangeBest". Shots in the range area alarm nobody.
- HUD: FIRE (hold for SMG) / PUNCH / AIM-LOWER / RELOAD / weapon switch with ammo,
  crosshair with bloom, scope overlay, HEADSHOT marker, health bar + red edges, round timer.
- Tests: /home/claude/work/casino/T6.java (body/head shots, aimbot range round, guard
  takedown, silenced vs loud).

### v33: the city, driving, police and wanted stars
- World is now x -112..112, z -82..80 (LM_STEP 0.33). CasinoCity: road grid avenues
  x = -92, -54, 54, 92 and streets z = -62 (North Ring), -36 (Back Street), 22 (The Strip),
  60 (Harbor Road); 8 m roads, 2 m lane offset, 3 m sidewalks; generated buildings with lit
  windows (seeded), skyline past the ring, street lamps; Police HQ block x 58..88 z -32..18
  (3 parked cruisers); Spray Shop garage x -76..-64 z 30..41 (booth CasinoCity.SPRAY).
  GROUND list feeds the map bitmap. The alley now opens onto Back Street.
- CasinoTraffic: all cars. AI traffic runs on rails (lane lines + Bezier turns, junction
  reservation so crossing cars wait), queues behind same-direction cars, brakes for people;
  hard hits knock a car off its rail and it steers back. Player driving: stick up = gas,
  down = brake/reverse, sideways = steer; max 24 m/s (54 mph). 3-circle collision vs walls
  and cars, damage, smoke < 35 hp, fire at 0 -> explodes after 4.5 s (blast kills within
  5 m, chains to cars). Get in / Carjack / Steal police car via actions; Get out.
- Police: heat 0..5 (stars = ceil). crimeSeen() only counts if someone sees you or a loud
  shot was just fired; killing a cop +2, shooting/punching a cop +1, carjack +0.6, stealing a
  cruiser +1. Cruisers spawn 30-95 m away (stars = count, max 4), route along the grid until
  they can see you, then chase/ram; on foot near you, 2 cops get out. 1 star: cops arrest
  (BUSTED -> released at the station, 200 coupon fine). 2+ stars or you aiming: they shoot
  (WASTED -> outside the casino). Lose them by staying unseen 8 + 5*stars s, or the Spray
  Shop (300 coupons: repaint, repair, stars cleared).
- Casino security only chases you near the casino now.
- Tests: T7 (driving, arrests, shootouts, evading, carjack, explosion), T10 (traffic flow:
  no wrecks/gridlock over 4 min on 5 seeds).

### v34: flicker fix, lock-on aiming, fairer police (user feedback)
- Flicker: DepthChooser asks EGL for a 24-bit depth buffer (falls back to 16); near plane
  0.3 (walk) / 0.25 (aim) / 0.4 (drive); vertex shader nudges atlas-textured and emissive
  (>0.3) vertices toward the camera; layered surfaces moved >= 1 cm apart (wall decor,
  hanging signs, back-room floors, diner tiles, road markings, blood, shadows at 0.025).
- Aiming: lock-on (findLock/trackLock): aiming or hip-fire locks the crosshair on the best
  person within ~29 deg (enemies first) and tracks their chest; dragging aims by hand for
  0.45 s and drops the lock. Red brackets on the locked person. FIRE button larger.
- Police: report(amount, why, copWitness): civilian-only reports cap at 2 stars; cops add
  freely. Shots fired count once per 6 s. Cruisers per star {0,1,1,2,3,4}. Cops chase your
  last known spot (lastX/Z) and search nearby intersections; on-foot cops go there too.
  Lose them after 6 + 3*stars s unseen. Cops only see you in their view (on foot 22 m with
  facing; cruisers 26 m, not straight behind).

### v35: fight system
- New `CasinoFight.java` holds all hand-to-hand logic. Each move has its own wind-up, recovery, reach, damage, knockback and guard break: JAB, CROSS, HOOK, UPPER, KICK, ROUND, STOMP, plus BLOCK / HIT / DODGE / STAGGER. Each person tracks the move they're in (`Person.act`, `actT`, `actWind`, `actDur`).
- Controls with fists: PUNCH chains jab→cross→hook; KICK becomes a roundhouse after punches; hold BLOCK (blocks take 12%, kicks break guard); DODGE moves you in the stick direction (or back) and nothing can hit you mid-dodge; punch on a downed person = stomp.
- Parry: block within 0.22 s of a hit → attacker staggers, "COUNTER!" slow motion, and your next punch is an uppercut.
- Fighter AI comes in four styles: BRAWLER, BOXER (blocks a lot, quick), DRUNK (slow, wild hooks), BRUISER (150 HP, heavy hits). Attacks are telegraphed with a glowing fist or foot and a yellow health bar. At most 2 swing at once; a second attacker flanks. Poise: after 2–4 clean hits a fighter covers up and swings back. A swing already coming in only stops for a knockdown. Below 22 HP, 40% of fighters run.
- A hit person fights back 45% of the time (tough guys always do), runs 40%, otherwise cowers. Street toughs challenge you every 70–140 s.
- Fists knock out instead of killing ("K.O.!"). "Search pockets" on a KO'd person gives 10–80 coupons (crime). A KO'd contract target can be finished off ("Finish …").
- Sound bit 256 is the block sound (`Sfx.BLOCK`). `world.cashDue` gets paid out through the fine path in the Activity.
- Off-device balance test: /home/claude/work/casino/T13.java (stand still / button-mash / block+punch vs 1–2 fighters of each style).

### v36: fixes from phone feedback (flicker, controls, driving, bar)
- **Flicker fix:** `Mesh.sortGround()` moves every flat ground triangle (y −0.01..0.06, facing up) to the end of the static mesh, lowest first. The renderer draws them last with depth writes off, so overlapping road/sidewalk/paint/threshold layers paint in order instead of fighting. A scan (/home/claude/work/casino/ZF.java) had found 8k+ exactly overlapping ground faces.
- The camera eases back out after a wall pulls it in (`camDistNow`), so it no longer pumps in doorways.
- Street lamps skip avenues and crosswalks (`clearOfAvenues`); one used to stand in the road at x −90.
- Headlights are now soft additive light pools: `PartSink.shadow` with a negative radius, drawn in a second pass of the shadow shader (`uCol`). The glowing road rectangle is gone.
- **Controls:**
  - Fixed MOVE stick in the bottom-left; you can grab it anywhere in the lower-left below the minimap.
  - While driving it steers only, with big GAS and BRAKE/REVERSE pedals at the bottom right. The stick only works as gas/brake if pushed past 0.7.
  - Push the stick all the way to run (1.65× speed).
  - The camera swings behind you while you walk. Dragging to look pauses that for 2 s (`lookT`).
- **Driving:** turns sharper at city speeds; hard steering above 10 m/s scrubs speed; letting go of the wheel within 20° of a road direction straightens the car. Test: T16 (corners at 12–16 m/s clean).
- **Cars are about 3× tougher:**
  - Walls only hurt above 8 m/s.
  - Car-on-car damage is lower.
  - The fire fuse is 9 s.
  - The blast radius is 5 m with less damage.
  - Cop bullets do 3 damage to your car.
- **The Last Call is open to the public:** door unlocked, no trespass zone. It's ready for bar games.
- **Lockpicking is easier:** window 0.11 − 0.014 per pin above 3 (min 0.055); overset margin 0.2.
- **Security is about half as fast:** guard trespass 0.4/s, view range 9 m, decay 0.35/s.
- **Map labels** are placed so they never overlap, long names wrap, and each has a dark backing.
- **Block Drop** pays Fun Coupons on every clear (a tenth of the points), shown live and on the game-over screen.

### v37: real pool, video slots, bigger city
- **Pool (`PoolGame.java` + `PoolActivity.java`)**
  - 8-ball with real physics on a 9-ft table: 1 ms substeps, rolling friction plus cloth drag, 0.95 ball restitution, 0.78 cushions, pocket jaws as posts, side/corner capture radii.
  - Balls are shaded per pixel as spheres. The number vector and stripe axis rotate as they roll.
  - Rules: break, groups set on the first legal pot after the break, fouls (scratch, wrong ball first, no hit) give ball in hand, the 8 early or on a foul loses, the 8 on the break is spotted.
  - **Controls:** touch the felt to aim, fine-aim strip below the table, pull the POWER bar down and release, spin ball (follow/draw), guide line with ghost ball plus object and cue paths.
  - **AI (`PoolGame.plan`):** tries the top 12 unblocked ghost-ball shots × 3 powers × 3 spins on copies and scores by position. If nothing pots, it plays a safety (edges or one-rail kick). Aim wobble = (1−skill)·0.03 rad.
  - **Opponents:** bar has Ray / Sally / Bob / Big Mo (stakes 50–500); casino has Vince / Duchess / Ice Man Ito / The Professor (stakes 500–5000). The stake goes in at the start; a win pays double; quitting forfeits. Practice is free.
  - **Tables:** `CasinoWorld.poolTable(x, z, venue)`. Casino high-stakes table (blue felt) at (11.5, −8); The Last Call table at (42.4, 11.2), with a bartender and two regulars added. Spot key "pool".
  - **Sounds:** `Sfx.CLACK`, `RAIL`, `POCKET`, `CUE`, plus `Sfx.play(ctx, id, volume)`. Fixed: `BLOCK` (v35) had no loudness entry and never played.
  - **Tests:** /home/claude/work/casino/TP*.java.
- **Video slots (`ThemeSlotMath.java` + `ThemeSlotActivity.java`)**
  - Eight original themes on one 5×3 / 20-line engine (Fruit Fiesta is 3×3 / 5 lines). Features: sticky wilds, expanding wilds, wild ×2/×3, mystery symbols, pick-3-chests, free spins with multipliers.
  - Every theme's `scale` is tuned to ~95% payback (TS.java, 1M spins).
  - The win is credited when you spin (the balance display holds it back as `pending`).
  - The island of 8 cabinets is at x 7..14, z −3, open to everyone, with a VIDEO SLOTS sign.
- **Atlas is now 1024×4096.** Themed machine screens/toppers sit at y 2048+ (`CasinoArt.THEMED` = 12); signs ≥ 28 sit at y 2440+. Preview.java now reads the `ATLAS` / `ATLAS_H` constants.
- **City:**
  - **Founders Park** (block x 58..88, z 26..56): fountain, hedges, paths, trees, benches, park lights.
  - **Gas 'N Go** (west block, z −6..18): canopy, pumps, shop, price sign. "Grab a snack" costs 10 FC and gives +35 health.
  - **Shop row** north of Back Street:
    - Burger Barn: "Eat a burger", 25 FC, full health.
    - Pixel Palace: "Play Block Drop at the arcade" (extra `arcade` skips the skill-tree lock).
    - Suds Laundromat.
  - **Street furniture** halfway between lamps on every street except The Strip (planter trees, benches, bins, hydrant + newsbox, mailboxes), all solid.
  - New PLACES and walk areas.

### v38: pathfinding, seating, serving staff (found with "Claude mode")
- **Claude mode tools:** `tools/claude-mode/` holds off-device checks in the spirit of Breach House's Claude mode. Its README lists them: motion trace with stall map, reachability sweep, nav ASCII map, seated-feet check, serving trace, perf, renders.
- **Pathfinding (`CasinoNav.java`):**
  - 0.4 m grid over the whole map. Solids are grown by `BODY` 0.32, cells are blocked by center, doorways are carved open, and road cells cost 6×.
  - A* with no corner cutting, a node cap, and string-pulled paths (40-cell window).
  - `CasinoWorld.goTo` walks straight when clear, otherwise follows the route, and repaths when the target moves more than 1.2 m or it stops making progress.
  - Used by wanderers, fighters (`stepPerson`), guard routes, guards chasing and cops on foot.
  - `crowd()` eases people apart; the player and seated people don't move, walkers give way.
  - **Results** (CM, 180 s): casino-floor bumps 11.7% → ~1%, city stalls over 1 s 97 → ~5. Every one of the 72 spots is reachable. Update cost ~0.25 ms.
- **Seating:**
  - Person `seatY` (stool 0.68, booth 0.45). Hips sit on the seat; the thigh angle is solved so the soles land on the floor, shins straight down. (Before, the knee bent the wrong way and the shins pointed out.)
  - Diner booths rebuilt with a low seat and backrest, plus a second booth guest.
  - TSit: every seated person's feet within 2 cm of the floor.
- **Serving staff (`setupServers` / `serve` / `drinking`):**
  - Staff pour at a tap, carry the glass, hand it across (bartender reach 2.3 m across the counter, diner waitress 1.9, casino cocktail waitress stands beside the guest), then return.
  - Guests hold the glass, sip every 5–12 s, and shout for another when it's empty.
  - New: casino service bar on the west wall with a "Cocktail waitress" serving every seated casino guest, and a diner "Waitress" with coffee.
- **Fix:** the hurt-fighter "run or fight on" decision reused `blockRoll`, which blocking overwrote, so it re-rolled until they ran. It now has its own field (`hurtDecided`); KOs are back to normal.

### v39: joystick fix, cars that look alive, real destruction
- **Joystick:**
  - `STICK_RING` 74 dp ring centered low in the corner; full speed at `STICK_FULL` 40 dp of travel (an inner ring shows it); dead zone 8%, then a 0.85 power curve.
  - You only grab it in the lower-left area (x < 42%, y > 42% of height), so your thumb never reaches the minimap.
- **Cars come alive (`CasinoTraffic.alive`):**
  - Pitch (±0.07 rad from acceleration), roll (±0.1 rad from speed × yaw rate), spring bounce.
  - Front wheels steer from the yaw rate (`steerVis`, up to ~32°).
  - Brake lights, reverse lights, AI turn signals.
  - Exhaust puffs (`CasinoWorld.exhaust`).
  - `drawCar(s, Car, ...)` keeps the body on its springs (`car` matrix) and the wheels on the road (`carBase`).
- **Bodies:** shoulder line, rocker strip, door seams and handles, two-level wheel arches, mirrors, plates, tailpipe, a roof lip, separate side glass.
- **Destruction:**
  - `impact(car, amount, byPlayer, dirX, dirZ, speed)` dents front / back / left / right (`dent[]` 0..1). Hooked into wall hits, car-on-car hits and blasts.
  - Ends crumple shorter, the hood buckles into a peak, side panels cave in and show bare scrapes.
  - Headlights break (light pools dim or go out).
  - Windshield spiderwebs; side glass shatters to black; bumpers come off as debris.
  - Sparks at impacts and along scrapes.
  - Debris (`traffic.debris`) bounces and settles, then clears after 45 s.
  - Radiator steam below 65 health, smoke below 35.
  - Explosions throw the shell up and blow off the hood and doors.
  - The spray shop repairs everything (`repair`).
- **Handling:**
  - Lateral slip when the turn asks for more than 11 m/s² of grip (3.5 with the handbrake).
  - New DRIFT (handbrake) button above BRAKE.
  - Skid marks (`traffic.skids`, up to 600) and a tire-screech sound (`Sfx.SKID`, bit 512).
- **Engine sound:** `Sfx.engine(ctx, on, rpm, volume)` is a looping 0.2 s four-cylinder note whose playback rate follows the revs through 5 gears; it pauses in onPause.
- **Checks:** `tools/claude-mode/CarFilm` (clean vs crashed renders) and `TDrive` (pitch, roll, slide, steer numbers). T16 corners pass at 8, 12 and 16 m/s.

### v40: see-through car windows with interiors
- **See-through parts:** a `PartSink.part` color whose alpha (top byte) is under 255 is deferred and drawn after all solid parts, blended, with no depth write (`seeM` / `seeC` / `seeG` in the Renderer, `uAlpha` in the fragment shader). Preview.java does the same, so renders match.
- **Car glass:** `SEE_GLASS` 0x6A1A2838 (tinted, see-through) for the windshield, back and side windows. Cracked windshields are `BROKEN_GLASS` (mostly opaque). Smashed side windows aren't drawn at all.
- **Interior:** cabin floor, front seats with headrests, rear bench (not on pickups), dashboard with gauges that glow while the car runs, and a steering wheel on the left.
- **Driver:** shown when an AI drives or you do: your shirt or jacket, skin and hair; AI drivers get stable random looks from `c.id`; cops wear uniforms and caps and have a partner. They sit low enough to stay under the roof (`hy = min(y1 + 0.42, top − 0.14)`).

### v41: real rims, Spray Shop Customs, lock-up garages
- **Rims:** the tire is 4 turned slabs (16-sided). The rim face has a lip, a dish, spokes and a hub cap. Six styles (`Car.rim`, `RIMS` colors): steel (bolt holes), five-spoke alloy, chrome six-spoke, gold mesh (10), black with a red lip, spinners (keep turning on `time`).
- **Car mods** (`CasinoTraffic.Car`):
  - Looks: `rim`, `neon` (strips under the car plus a see-through glow on the road), `tint` (0 clear, 1 dark, 2 limo), `stripes` (hood, roof, trunk), `spoiler`, `lowered` (−0.07 m).
  - Performance: `engine` 0–3 (+18% acceleration and +10% top speed per stage), `armor` 0–3 (−22% damage per level).
  - `Car.save()` / `Car.load()` turn a car into a line of text.
- **Spray Shop Customs** (`CasinoActivity.offerSpray` / `customize` / `pick`):
  - Opens whenever you stop in the booth (`sprayReady` no longer needs stars or damage).
  - Menu: hide-from-cops respray (300), repair (100, `traffic.fix`), paint (12 colors, 150), rims (100–1500), neon (6 colors, 600), tint (200 / 400), spoiler (500), stripes (300), lowered (400), engine (1000 / 2500 / 5000), armor (1500 / 3000 / 6000).
  - The menu comes back after each job until "Drive away".
- **Lock-up garages** (`CasinoCity.lockUps`):
  - Block x −88..−58, z −58..−40, facing Back Street; four bays (`CasinoCity.BAYS`) with sign 33 GARAGE. Spot "garage" buys it for 5,000 FC (flag `own:garage`).
  - `world.garageSave()` / `loadGarage()`: the Activity saves the bay contents to Prefs `casinoGarage` whenever they change (checked every 90 frames) and reloads them at start, nose out.
  - Test: `tools/claude-mode/TGarage` (save, reload, match).

### v42: full-screen candlestick chart
- **`FullChartActivity`** (fullSensor orientation; it handles rotation itself so the view keeps its place).
  - Opened by the ⤢ button next to "Look up" on ChartActivity, or by turning the phone sideways while ChartActivity is open (`OrientationEventListener`; 65–115° or 245–295° held 450 ms, re-armed once back upright).
  - Top bar: back, symbol + price + day change (vs yesterday's regular close), bar chips 1m / 5m / 15m / 1h / D / W / M, Pre/Post toggle (intraday only), style picker (Candles / Hollow / Line / Area), indicator picker (Volume, VWAP, MA 9 / 20 / 50 / 200).
  - Prefs: `fcBar`, `fcType`, `fcInd`, `fcExt`.
  - Refreshes every 30 s (intraday) or 120 s, keeping your place, and follows the newest bar if you're at the right edge.
  - **Gestures:** pinch zooms around your fingers, drag or fling scrolls back, double-tap jumps to now, press and hold gives a crosshair (date/time tag, price tag, O/H/L/C, change and indicator values in the legend), tap clears it. Rotating keeps the candle size, so landscape shows about twice as many bars.
- **`FullChart`** (no Android): the math (`sma`, VWAP reset each exchange day, `inSession` from the regular session in exchange time, yesterday's close, `niceStep`) and all drawing through a `Pen` interface.
  - Candles are green 0xFF22C55E / red 0xFFEF4444, wick ≈ 14% of spacing, body 72%; extended-hours candles are dimmer and their background shaded.
  - Volume bars take 18% of the height under the price. Day separators on intraday charts; last-price dotted line with a tag on the axis; legend shows PRE-MARKET / AFTER HOURS.
- **`MarketData.fetchBars(symbol, bar, extended)`:** 1m (5d), 5m (1mo), 15m (1mo), 60m (6mo), 1d (5y), 1wk (10y), 1mo (max), enough history for a 200 MA. Series gains `gmtOffset`, `sesStart`, `sesEnd` (regular hours in exchange minutes).
- **Off-device checks:** `tools/chart-preview/ChartPreview` (Java2D pen with fake 5-day pre/post data, renders any size) and `TChart` (session count, VWAP resets, MA200 start, grid steps). Compile them against a MarketData stub that has just Series and `intraday()`.

### v43: Week ahead (market movers, rate odds, heads-ups)
- **`WeekActivity`** (Market → Tools → "Week ahead"; comes with the `m_econ` unlock, no new tree node). The row shows the verdict for the week.
  - Verdict card: Big week (a very-high-impact report) / Worth watching / Quiet week, the movers, and one line about next week.
  - Rate odds card: what traders expect from the next Fed decision (`RateOdds`).
  - Day by day, Mon–Fri (on a weekend it shows the coming week): each report with its time in the phone's zone and a hawkish / dovish line. Events from the app's own Calendar show on their day, so one-off things (hearings, earnings) can be added by hand.
  - Next week list, two heads-up switches, buttons to the Economic calendar and the Calendar.
- **`Econ`** (no Android): the date tables now live here and `EconActivity` points at them, so there is one copy to update. Also `LEVEL`, `ET_MINUTES`, the `HAWK` / `DOVE` playbook text, `weekStart`, `between`, `sunday()`, `reminder()`, `nextAlert()`, `todayText()`.
- **`RateOdds`**: FedWatch-style sum. Fed funds future for the meeting month from Yahoo (`ZQ` + month letter + 2-digit year + `.CBT`, e.g. `ZQZ26.CBT`), today's overnight rate from FRED `DFF`. New rate = (month average × days − old rate × meeting day) / days left. If fewer than 10 days are left after the meeting and the next month has no meeting, it reads the next month's contract instead. **Not yet checked against live data on a phone**: if the card says it couldn't work out the odds, the Yahoo ticker is the first thing to look at.
- **Heads-ups** (`WeekAlerts`, `WeekReceiver`, channel "Week ahead"): Sunday 6 PM summary of the week, and one an hour before each High / Very high report. One alarm waits at a time and sets the next when it fires. Prefs `weekSun`, `weekMorn` (both default on). Rescheduled from `App` and `BootReceiver`.
- **Wake screen:** `RingActivity` lists today's reports above your own events (only with `m_econ`).
- **Checks:** `tools/week-check/TWeek` (weekday dates, week picking, heads-up order, wording, odds sums). Compile with `Econ`, `RateOdds` and a MarketData stub that has `Sym`, `Series`, `fetch()` and `http()`.
- No consensus forecasts and no news feed: nothing free and keyless supplies them. Ideas: a `week.json` Claude writes each Sunday that the app downloads.

### v44: Block Drop gems and the melt
- **Gems:** `BlocksActivity.gem(color, size)` paints a step-cut gem (table, four lit facets, a band of fire, a glint, dark rim) into a bitmap; `Gems` keeps the seven at the view's cell size and they are stamped each frame. Colors: aquamarine bar, topaz square, amethyst tee, sapphire and fire-opal hooks, emerald and ruby steps.
- **The melt:** a full row no longer vanishes. `land()` marks `clearRow[]`, pays score and coupons at once, sets `clearing` (with `running` false, so every control is ignored) and posts `endClear` after `CLEAR_MS` (950). `BoardView.melt()` draws static first (jagged bolts with split-color edges, a row flare, thin bands across the board; stronger on four rows), then each gem sags into a puddle and drips. `finishClear()` then collapses the rows, records `fallBy[]` so the rows above ease down over `SETTLE_MS` (240), deals the next shape and restarts the tick.
  - Pausing or leaving the app mid-melt calls `finishClear()` first. `newGame()` resets all of it.
  - Fall speed, scoring, coupons and KP are unchanged. Owner asked for the melt to be slow enough to admire.
- **Extras:** a white flash where a shape locks; a callout above the rows (SINGLE / DOUBLE / TRIPLE / FOUR!, coupons won, LEVEL n or STREAK xN for clears on consecutive shapes); `Sfx.ZAP` (crackle, buzz, falling tone; plays in "Sound: on" only).
- **Look:** dark gradient well with a hairline frame in the accent color that brightens during the static; NEXT sits in a card and is centered on the shape; side panel is caption-over-number (ROWS, LEVEL with a ten-row progress bar, BEST, WON, WALLET); DROP is the gold button. Owner likes the score size as it is.
- **Checked off the phone** with a throwaway Java2D stand-in for android.graphics (not in the repo): rendered the gems and melt frames, and ran 600 random boards to confirm rows collapse and score exactly as before.

### v45: Block Drop toned down (owner feedback on v44)
- Owner found v44 too shiny and bright, disliked the lightning, and found the pause a touch long.
- **Stones, not polished gems:** `COLORS` are darker and earthy (patina teal, old gold, plum, slate blue, burnt copper, moss, garnet). `gem()` now uses soft warm highlights (`WARM`), no glint or fire band, plus specks and a few scratches seeded by the color so each kind always looks the same.
- **Gold glow replaces the static:** `bolt()` and all the interference are gone. `melt()` draws a gold halo over the full rows and a brighter band running left to right; each stone turns gold as the band passes, then sags, drips and throws a couple of sparks. `glowAt(t)` sets the strength and also warms the frame.
- **Shorter pause:** `CLEAR_MS` 950 → 720.
- `Sfx.ZAP` is now a warm falling tone with two soft chimes (no crackle). Lock flash and callout are warm gold instead of white.

### v46: Block Drop crucible and ember (owner's idea)
- **Crucible:** the level bar under LEVEL is now a little pot (`Crucible`) that fills with gold over the ten rows of a level; its rim glows while an ember is waiting or in play.
- **Ember:** crossing each ten rows sets `owed++`; `spawn()` then puts `EMBER` (kind 7) into NEXT instead of drawing from the bag. It is a single cell (all four `cells` on one spot), can't be turned, and is never written to the board. A gold ring at its landing spot shows its reach.
- **Landing:** `land()` hands off to `detonate()`: every stone whose center is within `EMBER_REACH2` (5, about 2.2 cells) is marked in `blastMask`, scores 10 × level each, and pays a tenth of that in coupons. It reuses the clear hold (`clearing` with `blast` true); `melt()` draws a gold burst and melts the marked stones outward from the middle; `finishClear()` just empties those cells. **Nothing above the hole falls.** Callout: MELTDOWN, stones, coupons.
- `COLORS` has an eighth entry for the ember; `SHAPES` and `BOX` still have seven, so anything indexing them must skip `EMBER`. `Sfx.BOOM` plays quietly with `Sfx.ZAP`.
- Checked off the phone: earning, NEXT, reach, payout, empty-board ember, pause mid-blast, and that the bag never deals an ember.

### v47: setup rating and support / resistance on the full chart
- **Unlock:** new PERK node `m_rating` ("Setup rating and levels", Market branch, 30 KP, level 2). Without it the two new chips show a lock and open the skill tree.
- **`Rating`** (no Android): `rate(Series, intraday)` scores a chart from −100 to +100 with reasons. Points: price vs MA20 (12) and MA50 (12), MA20 vs MA50 (8), MA20 slope against ATR (8), RSI 14 (15, tapering past 70 / 30), MACD above signal (10) and histogram direction (8), price vs VWAP on intraday (15), volume ≥ 1.3× normal behind the last five bars (12). The score is points earned over points possible, so charts with no volume or VWAP still rate. Flipping a chart upside down flips the score exactly. Labels at ±25 and ±60. `overall()` puts the short timeframes (first four) against the long ones in one line.
- **Timeframes:** `Rating.TF` = 1m, 2m, 5m, 15m, 1h, D, fetched one after another with the new `MarketData.fetchInterval(symbol, interval, range)` (regular hours only), refreshed every two minutes while the chart is open.
- **On the chart:** a third legend line with each timeframe's score (`State.showRate`, `State.rates`; `FullChart.priceTop()` moves the price panel down 18dp for it and the activity's `priceAt()` uses the same). The "Rating" chip shows the average and opens the full breakdown; the dialog can hide the strip (`fcRate`).
- **`Levels`** (removed in v49; see below): swing highs and lows (three bars each side) over the last 400 bars, grouped when within 0.6 ATR (or 0.15% of price), kept when touched twice or more, strongest four. "Levels" chip picks the sources (`fcLv` bitmask): this chart, 15m, 1h, Daily, Weekly, each in its own color; borrowed timeframes are fetched with `fetchBars` and cached ten minutes. Lines only draw when inside the visible price range; S or R is decided against the last price; bigger timeframes get label priority.
- **Checks:** `tools/rating-check/TRating` (needs a MarketData stub with `Series`, `intraday()` and `BAR_LABELS`). The chart preview tool can draw the strip and lines by setting the new State fields.
- **Not checked on a phone:** the live fetches (2m bars in particular) and the dialogs. Owner was told a watchlist scanner ranked by rating, and rating alerts, could come next.

### v48: Chart school (technical analysis quiz)
- **Where:** Market → Tools → "Chart school". New FEATURE node `m_school` (Market branch, 15 KP, level 1) opening `TaQuizActivity`.
- **`TaQuiz`** (no Android) makes the questions. Topics: everything, support and resistance, candlestick patterns, trends and breakouts, concepts only.
  - A written bank of 47 multiple-choice questions (`BANK_LEVELS`, `BANK_TRENDS`, `BANK_CANDLES`: question, right answer, three wrong, why), dealt from a shuffled `Deck` with no repeats until it is used up.
  - Picture questions are generated fresh each time: `whichLine` (four lettered lines over a range; pick the support or resistance), `edgeEvent` (breakout, breakdown, rejection or bounce at a range edge), `roleReversal` (a broken level retested), `trend` (up, down, range, or rolled over), `pattern` (18 candlestick patterns, either "name it" or "what does it hint at") and `doji`. Bearish patterns are the bullish chart flipped over, so each pair is built once.
  - `TaQuiz.draw(Pen, Q, w, h, d)` draws the chart through `FullChart.Pen`: candles, dashed lines with letters, and a shaded box over the candles to look at.
- **Screen:** topic row, running score, picture, question, four answers; after answering it marks right and wrong, explains why, and shows Next. Stats `taTotal`, `taRight`, `taStreak`. Pays 1 KP per 5 right answers, up to 10 a day (`taBank`, `taKp`, `taKpDay`).
- **Checks:** `tools/quiz-check/TQuiz` confirms 20,000 questions are well formed, every drawn pattern has the shape its name promises, and the keyed answer on each picture type is right. Pass a file name to get a sheet of sample pictures.

### v49: typed-in lines, ticker box and watchlist menu on the full chart (owner feedback on v47)
- Owner disliked the automatic support / resistance lines and prefers to place his own. **`Levels.java` is gone**, along with its chip, fetches and drawing. Don't bring auto-levels back unasked.
- **Your lines:** "Lines" chip opens two price boxes. Saved per ticker and timeframe (`fcLines_<SYMBOL>_<bar label>` = `p1;p2`), or one pair for every timeframe when the box is ticked (`fcLinesAll_<SYMBOL>` = 1, stored under `..._all`). `State.userLines` holds them; `FullChart.draw` draws each as a solid line with a tag on the price axis, mint and marked S when under the last price, rose and marked R when over it. A line outside the visible range shows as a small arrow note at the top or bottom edge. Free: not behind the skill tree.
- **Changing ticker without leaving:** tap the title or the "Ticker" chip to type one (`typeTicker()`), or the "Watchlist" chip for a drop-down of `marketWatch` (`pickWatch()`). `switchTo()` cleans the input with `MarketData.clean`, reloads bars, lines and ratings, and goes back to the previous ticker with a message if the new one can't be loaded (`prevSymbol`).
- `m_rating` is renamed "Setup rating" and now only gates the rating.
- A mistake to learn from: a cut-between-two-markers patch removed fields and two methods that sat between the markers. It was caught by the whole-app `javac` pass (missing non-Android symbols) and restored from git. Check what lies between markers before cutting.

### v50: Week ahead wording for a hiking cycle, CME FedWatch link
- By December 2026 the Fed was **raising** rates (target 3.75% to 4.00%, a quarter-point hike on Dec 9 priced near 96%), but `Econ.HAWK` / `DOVE` talked about "rate-cut odds". Reworded to hold in any cycle: "rate expectations move up / ease". Don't write cut-only or hike-only wording there again.
- Owner asked for CME's own FedWatch numbers. CME has no free feed and its site blocks automated reading, so the card keeps working the odds out from fed funds futures (the same method) and now has an "Open CME FedWatch" link to the official page, also shown when the sum fails.
- `RateOdds.meetingMonthPrice()`: if the dated contract ticker doesn't answer and the meeting is this month, it tries the front-month `ZQ=F`, which is the same contract.
- Still not confirmed on a phone that Yahoo answers for `ZQZ26.CBT`; it can't be fetched from the build sandbox.

### v51: classic reel machines, "Games" list that walks you there

- **Classic reels** (skill tree, Casino branch, `classics`, 40 KP, level 2): eight three-reel
  machines in a new bank in the south-east of the main floor. `ClassicSlotMath` (pure Java) holds
  the reel strips, virtual-reel weights and pay rules, and works out the exact payback, hit rate
  and top-prize odds by listing every stop. Names are our own: Triple Sevens, Golden Doubler,
  Triple Brilliant, Tenfold Fortune (1 line), Liberty Bell, Cherry Bomb (3 lines), Five Alarm
  Sevens (5 lines, free spins), Diamond Line 5X (5 lines). All pay 95 to 96.6% at 3 coins.
  `tools/classic-check/TClassic.java` checks the paybacks and pay rules: run it after any change
  to strips or pays.
- `ClassicSlotActivity` draws the cabinet (marquee, curved reels, LED meters, deck buttons, pull
  lever, paytable glass). Coin sizes 1/5/25/100, 1 to 3 coins a line. Odds button shows the
  numbers for the machine.
- **Easier sitting down**: games can be used from 2.4 m instead of 1.5 m (`GAME_REACH`). New
  **Games** button on the casino screen lists every open game nearest first; picking one walks
  you there (`CasinoWorld.walkTo`, uses the nav grid) and sits you down. Moving the stick
  cancels. `tools/walk-check/TWalk.java` walks from the front door to every game.
- Machine art for the floor lives at y 3000+ on the atlas (`CasinoArt.CLASSICS`), sign 34.
- Not yet tried on a phone: the cabinet screen's touch layout, the Games button position.

### v52: 31 more recipes, steamed vegetables first (owner request)

- `MoreRecipes.java`: 14 steamed vegetables (times from lid-on, chop-and-rest for broccoli-type
  vegetables, mustard powder for frozen ones), 4 sauces, 13 more meals. One row per recipe,
  ingredients and steps split on `|`. `Recipes.count()/name(i)/...` cover old and new by one index.
- The recipes screen is now grouped: Steamed vegetables (with a short rules note), Sauces,
  Dinners (the first 14), More meals. Same skill-tree node (`l_recipes`), nothing newly locked.
- To add recipes: add a row to `MoreRecipes.ALL`. The owner wants more of these.

### v53: motel rooms to rob, sneaking, inventory, selling stolen goods (owner request)

- **Starlite Motel rooms 3 to 6 are real rooms** (`CasinoPlaces.motelRoom`), each with a locked
  door (3, 3, 4, 5 pins), a nightstand, a suitcase (2 pins) and a room safe. Plus the **motel
  office** (3 pins): the till, and the **master key** (`key:motelkey`, kept for good) that opens
  rooms 3 to 6 without picking (`Door.master`).
- **Daily**: the room and office doors and their containers carry the day in their id
  (`room3@<day>`), so they relock and refill every day. `CasinoWorld.today` must be set before
  the world is built; the screen drops saved flags with an old `@day`.
- **Guests**: about half the rooms have someone in each day (`CasinoLoot.occupied`), sitting on
  the bed watching television with their back to the door. They can't see the door, suitcase or
  nightstand, but they do see the safe. Being seen in a room is trespassing (zone 2).
- **Sneak** button (and a row in the inventory): half speed, people must be within 5.5 m instead
  of 9 m to see you, suspicion builds 40% slower. New **hearing**: where you're trespassing,
  running is heard within 4.5 m and walking within 2 m even from behind (not through walls or
  shut doors); sneaking is silent. Soft-sole shoes cut the distance by 40%.
- **Stolen goods** (`CasinoLoot`, pure Java): 15 items in three tiers. Containers give coupons,
  items and sometimes lockpicks, fixed per container per day. Carried in Prefs `casinoBag`
  ("watch:2,laptop:1"), 12 slots, 30 with the Big duffel bag (Lucky Pawn, 800).
- **Inventory** replaces the old Bag list: money, tools, weapons, wearing, stolen goods with
  values, collection. Lucky Pawn has "Sell stolen goods" and a 25-lockpick pack (100).
- Everyone gets 15 lockpicks once (`picksGift53`).
- `tools/motel-check/TMotel.java` checks the rooms, guest sight lines, sneaking, hearing, loot
  values and the bag. An average room is worth about 2,850 coupons.
- Not yet tried on a phone: the Sneak button position, the inventory dialog's look, how hard the
  occupied rooms feel. There is no crouching pose yet: sneaking only changes speed and detection.

### v54: Stopwatch, eight kinds on one screen (owner request)

- Skill tree: Life tools, `l_stopwatch`, 25 KP, level 2. Portrait.
- `Watches.java` (pure Java) keeps all the time: `Watch` (laps), `Countdown`, `Seq` (phases in a
  row: intervals, focus sessions, breathing), `Chess` (two-sided game clock) and `All`, the whole
  set saved as text in Prefs `stopwatch`. Times are wall-clock ms, so things keep running while
  the app is shut. `tools/watch-check/TWatch.java` checks it.
- `StopwatchView.java` draws everything by hand (no widgets): a row of types, then one face per
  type. Types: Stopwatch (dial + laps, best green, worst red), Timer, Intervals (Tabata and
  other presets, custom), Focus (25/5 style), Game clock, Multi (up to 8 named stopwatches),
  Kitchen (up to 8 named countdowns; presets match the steaming recipes), Breathe.
  It talks to the screen through `StopwatchView.Host`, which is how it is previewed off-phone.
- `StopwatchActivity` saves, makes the sounds (ToneGenerator on the alarm stream) and shows the
  dialogs. `StopwatchAlerts` + `StopwatchReceiver` post a notification when a countdown ends or
  a focus phase changes while the screen is shut (one alarm for whatever is next).
- Not yet tried on a phone: the beeps, the notification, the number-picker dialogs.
- To add a type: a constant and name in `Watches`, a face in `StopwatchView.onDraw`.

### v55: watched company events in Week ahead (owner request)

- `Econ.Ev` now carries its own name, time, level and "goes well / goes badly" text for one-off
  events (`Econ.WATCH`, built by `Econ.watchList()`). Regular reports still use the arrays.
  Use `e.name()`, `e.level()`, `e.etMinutes()`, `e.upText()`, `e.downText()`, never `NAMES[e.type]`.
- Added for Dec 2026: Broadcom earnings (Dec 9, after close), Nvidia 10-Q extended deadline
  (Dec 9, 5:30 PM ET cutoff), Huang before the House intelligence committee (Dec 10, time not
  announced, shown at the open), Oracle earnings (Dec 14, expected, not confirmed), Micron
  earnings (Dec 17). They get the 1-hour heads-up like other big events.
- These go stale once past; replace the list when the owner names new things to watch.

### v56: top-down setup rating, quieter averages, overnight labelling (owner feedback)
- **Rating reads from the top down.** `Rating.TF` is now W, D, 4h, 1h, 30m, 15m, 5m, 2m, 1m. The owner picks the timeframe to scale down to (`State.rateSel`, pref `fcRateTf`, default 30m; "Down to: ▾" button in the rating dialog → `pickRateTf`). Only W through the chosen one are fetched, shown on the strip (with › between) and counted.
  - `Rating.summarize(results, sel)` replaces `overall` / `overallScore`: bias = weighted average of the timeframes above sel (weight sel−i+1, so weekly counts most), trigger = sel's score, score = 60% bias + 40% trigger. `breaksAt` says where agreement from the top stops. Lines like "Pullback on the 30 minute inside a bigger uptrend".
  - 4h bars are built from 60m ones (`Rating.fourHour`: four at a time within each exchange day, so 9:30–1:30 and 1:30–4:00). One 60m download (1y) feeds both 4h and 1h.
  - **More indicators per timeframe:** price vs 9 MA and 9 vs 20 (the owner noticed the 9 was missing), price vs 200 MA and 50 vs 200 (when there are 200 bars), ADX 14 with +DI/−DI (`Rating.adx`), swing structure HH/HL vs LH/LL (`Rating.swings`, 3 bars each side, last 80), breakout of the prior 20 bars' high/low. Existing: 20, 50, 20 vs 50, 20 slope, RSI, MACD ×2, VWAP (1h and under, `vwapOk`), volume.
  - Ranges: 1wk 5y, 1d 2y, 60m 1y, 30m 1mo, 15m 1mo, 5m/2m/1m 5d.
- **Averages toned down:** muted legend colors (`C_MA*`, `C_VWAP`), lines drawn thinner (1.1dp, VWAP 1.4dp) and see-through (`LINE_ALPHA` 0x8C, `VWAP_ALPHA` 0xA6).
- **Overnight / 23-hour trading (began Dec 6, 2026):** Yahoo's free chart feed still returns only 4:00–9:30 and 16:00–20:00 ET with `includePrePost`, nothing for 20:00–04:00 (per a third-party probe on Dec 7; not verified from here, no network to Yahoo). No keyless source with overnight bars was found. What the app does: `FullChart.sessionName` labels any bar 20:00–04:00 as OVERNIGHT (so they show correctly if Yahoo adds them), and the title says which session the price is from, or "last trade 7:59 PM ET (no overnight feed)" when the newest bar is over 20 minutes old outside regular hours.
- **Checks:** `tools/rating-check/TRating` (all pass: new indicators, 4h building, top-down summaries, flip symmetry), `tools/chart-preview/PrevRate` (render with the strip).
- **Not checked on a phone:** live 30m and 1wk fetches, the picker dialog.

### v57: swipeable Market cards, single-timeframe rating, 30m chart, overnight quote line (owner feedback)
- **Market home cards swipe.** Each `Card` has its own range `r`, a row of small range tabs under the chart (tap to jump) and a per-range cache (60 s). `ChartView` handles the touch: a sideways drag past the slop claims the gesture from the ScrollView, the line follows the finger and fades; releasing past 18% of the width slides it out and calls `Listener.swipe(dir)` (left = longer range), and `slideFrom` slides the new line in. Ends rubber-band. A tap still opens ChartActivity (with the card's range); long-press still removes. The buttons at the top set every card.
- **Rating has two views** (pref `fcRateView`): "Just this chart" (`showThisTf`: rates the bars already on screen with extended hours removed via `Rating.regularOnly`, full reasons) and "Top-down" (`showTopDown`: summary, one line per timeframe, full reasons only for the trigger). Each dialog has a button to switch to the other.
- **30m chart button.** `BAR_LABELS` is now 1m, 5m, 15m, 30m, 1h, D, W, M; `MarketData.BAR_D` / `BAR_M` replace the hard-coded 4 and 6; `intraday(bar)` is `bar < BAR_D`. Saved choice moved to pref `fcBar2` (old `fcBar` values ≥ 3 shift by one).
- **Overnight price.** Yahoo's site shows an overnight quote beside the close (owner's screenshot) though its chart has none. `MarketData.extendedQuote(symbol)` does Yahoo's cookie + crumb handshake (fc.yahoo.com → /v1/test/getcrumb → /v7/finance/quote) and `parseQuote` picks the newest non-regular `*MarketPrice` whose `*MarketTime` is after the regular close, whatever its prefix (pre, post, overnight). Outside regular hours the full chart's title appends e.g. "· Overnight 647.21 (−0.99%) 10:00 PM ET" plus bid/ask when present. **Untested against the live endpoint** (no network to Yahoo from the build machine; the overnight field's exact name is a guess the parser doesn't depend on). Fails silently to the old "last trade ... (no overnight feed)" text.
- **Checks:** `TRating` (now also `regularOnly` and `tfOf`). Stubs need `BAR_D`, `BAR_M`.
- **Not checked on a phone:** the swipe feel, the quote handshake.

### v58: highs and lows in the rating
- `Rating.Result` carries `hi20` / `lo20` (last 20 bars, current one included) and `swingHi` / `swingLo` (latest swings from `Rating.swings`). `Rating.levels(r)` formats them; both rating views show them under each timeframe's score.

### v59: high / middle / low gauge on Market line charts
- `MarketActivity.ChartView` draws three see-through 3dp bars across each card's chart at the range's high, midpoint and low, each with its price in a dark pill on the left edge (so the newest prices stay clear). Cards are a little taller (104dp, 140dp for the big ones).
- Owner reports the overnight quote line (v57) still doesn't show; he'll use Nasdaq futures (NQ=F, already in the extras list) overnight. Not investigated further: needs a device log of what `extendedQuote` gets back.

### v60: shorter full-chart title
- Owner asked for the "last trade 7:59 PM ET (no overnight feed)" text to go: it crowded the top bar. Removed. The title now adds at most a short session word ("· After hours") or, if the quote line ever answers, "· Overnight 647.21 (−0.99%)" with no time or bid/ask.

### v61: practice trading (pretend dollars)
- **`PaperBook`** (no Android): the account, orders, fills and review.
  - $25,000 start (reset offers 5k / 25k / 50k / 100k), buying power 4× the balance minus open and waiting exposure.
  - `place(...)`: long or short; market now, or wait for a price (above the market = breakout entry, below = pullback); optional stop and target, each refused if on the wrong side.
  - Fills: `onBar` (finished bars: a waiting order fills when the bar reaches its price, at the open if it gapped past; an open trade exits at stop or target, stop first if one bar touches both, at the open on a gap; the fill bar can't also exit it) and `onPrice` (the bar still forming, as a single price). `seen` = max(last bar, time placed), so nothing from before the order can fill it on any chart.
  - Each trade keeps: first stop (R is measured from it even if the stop is moved), best/worst price while open, chart timeframe, setup rating at entry, minute of the exchange day, a note.
  - `stats(closed, lastN, start)`: win rate, average win/loss, profit factor, per-trade average, average R, max drawdown, streaks, exits by stop/target/hand, hold time, how much of the best price winners kept, splits by side, time of day and with/against the rating, and the account curve. `insights(stats)` turns them into plain sentences.
  - Saved as tab-separated lines in pref `paperBook` (`Paper.load` / `Paper.save`).
- **`Paper`** (Android side): `apply(book, symbol, series)` runs a chart's bars past the book (all finished bars, then the last close as a price); `sync(book, prices)` downloads 1m bars (5m if the oldest trade is over 4 days stale) for every symbol with a live trade, which is how stops and targets get hit while the chart or the app was closed.
- **Full chart:** new **Trade** chip. No trade on → the ticket (Buy / Sell short, shares or dollars-to-risk sizing, entry blank = market, stop prefilled at the last swing and target at 2:1). Trades on → close, cancel, move stop/target, new trade, desk. Entry/stop/target are drawn as dashed tagged lines (`State.tradeLv/Txt/Col`); the chip shows open P&L; every refresh calls `checkPaper()`.
- **`PaperActivity`** ("Practice trading desk", button at the top of Market): account card, open and waiting trades with live P&L and Close/Cancel, Review (Last 5 / 20 / 100 / All: curve, stats, insights, splits), trade log with tap-for-detail and notes, reset. Syncs every 30 s while open.
- **Checks:** `tools/paper-check/TPaper` (50 checks: fills, gaps, shorts, waiting orders, refusals, save/load, stats). All pass.
- **Not checked on a phone:** every dialog and the desk layout. Prices are the free Yahoo feed (can lag); fills only update while the app is open or when it's next opened.
- **Ideas the owner was offered next:** daily loss limit and max-trades rules, replay mode (practice on past days bar by bar), trailing stops / break-even / partial exits, commission and slippage, tags for setups, per-setup and per-ticker reports, screenshots of the chart at entry and exit, weekly report card, goals/challenges paying Fun Coupons, CSV export.

## v62: Paper trading put back, trade from any chart, replay mode

- **Fixed a v61 mistake.** v61 wrote a new screen over the existing `PaperActivity` (the
  Paper trading account in `Book` "paper": cash, positions, history, Performance). The saved
  data was never touched, only the screen. `PaperActivity` is restored from v60. **Before
  adding a class, check the name isn't already taken.**
- **One simple ticket everywhere** (`PaperTrade.ticket`): shares or a dollar total, optional
  stop loss and target; Buy / Sell / Cancel. It trades the Paper trading account. Opened from
  the Paper trading screen, the **Trade** button on the Market chart (`ChartActivity`) and the
  Trade chip on the full-screen chart. Needs the `m_paper` unlock.
- **Stops and targets** on paper positions: one pair per ticker in pref `paperStops`
  (`Guards`, pure Java). Checked whenever fresh prices arrive on any of the three screens;
  a hit sells the whole position (gap = fill at the open; both in one bar = the stop) and
  writes it to the account's history and Performance log. Nothing runs in the background, so
  a stop only fills the next time a screen loads prices.
- **Replay mode** (full-screen chart, Replay chip): pick how far back to start, later candles
  are hidden, Next / Play reveal them, Buy / Sell places long or short trades with the same
  simple ticket. Replay uses its own money (`PaperBook`, pref `replayBook`), never the Paper
  account. Leaving the replay closes its open trades. The rating strip and top-down rating
  are off during a replay (they'd show the future); the this-timeframe rating still works.
- v61's "Practice trading desk" is now `TrainerActivity`, "Replay trainer review" in Market's
  Tools: stats, insights and log for replay trades.
- Tests: `tools/paper-check/TGuards.java` (25 checks), `TPaper.java` (50).

## v63: setup rating grows up (scanner, proof, history, names, dips, alerts, weights)

All rating maths stays in `Rating.java` (pure Java); `RateTools.java` holds the dialogs.
- **Rating menu.** The Rating chip on the full-screen chart opens one list (`rateHub`): this
  chart, top-down, long-term dip check, track record, rating history panel, strip, scanner,
  flip alert, weights.
- **More inputs.** RSI divergence, stretch from the 20 average (in bar-sizes, leans against
  the move past 2.5), and strength against the market (`RateTools.BENCH` = QQQ, last 20 bars;
  skipped for indexes, index funds, futures, crypto). `Rating.marketWarning` flags a bullish
  stock in a bearish market and the reverse.
- **Setup names** (`Rating.setup`): breakout, pullback to the 20 in an uptrend, extended,
  chop, and so on.
- **Weights** (`Rating.W`, nine groups, pref `rateW` as percents). `RateTools.init(ctx)` must
  run before rating anywhere new (chart, scanner and the alert job already do).
- **Track record** (`Rating.backtest`): at each of the last 500 bars the rating is rebuilt
  from only the bars up to then (260-bar look-back) and compared with price 5 and 10 bars
  later, by band, with a plain verdict. No market comparison in it.
- **Rating history panel** (`State.showRateLine`, pref `fcRateLine`, off by default):
  green/red bars under the chart from `Rating.historyOn`. Works in replay.
- **Long-term dip score** (`Rating.dip`, two years of daily bars, 0-100): quality of the long
  trend, discount from the 52-week high, timing. A broken long trend is capped at 35
  ("falling knife"); under 5% off the high is "no dip". Price only, and the text says so.
- **Scanner** (`ScanActivity`, Market > Tools > Setup scanner, needs `m_rating`): watchlist
  plus held tickers; daily / weekly / 1 hour / 15 minute; sorted best setups, weakest, or
  long-term dips.
- **Suggested stop and target** (`Rating.plan`): last swing if it's 0.5 to 4 bar-sizes away,
  else 1.5 bar-sizes; target 2 to 1. One optional button on both tickets.
- **Rating alerts**: `Alerts.Item.kind = RATING` with a timeframe; same 15-minute background
  job as price alerts. Set from the rating menu or the Alerts screen.
- Tests: `tools/rating-check/TRating2.java` (37 checks); preview `tools/chart-preview/PrevHist.java`.
- Not checkable off the phone: live downloads in the scanner, the dialogs, alert timing.

## v64: Market Theory

One score for the whole market (-100 bearish to +100 bullish), a name for the kind of market
and the kind of day, and how that kind of day is usually traded.
- `Theory.java` (pure Java, tests in `tools/theory-check/TTheory.java`, 33 checks). Parts and
  weights: trend of the four indexes 30 (daily setup rating blended with 50/200-day position),
  breadth 20 (11 sector funds over their 50/200-day, RSP against SPY, the seven biggest
  stocks), the VIX 20 (level, against its 20-day, against VIX3M), risk appetite 15 (HYG vs
  LQD, XLY vs XLP, Russell vs S&P), rates and dollar 5, today's SPY tape 10 (6 when shut),
  reaction to recent reports 5.
- Regimes (`R_*`): calm uptrend, uptrend with nerves, pullback, correction, downtrend, rally
  inside a downtrend, recovery attempt, panic, sideways range. Day types from SPY 5-minute
  bars (`Theory.tape`): trend day up/down, range day, gap being sold/bought, opening half
  hour, pre-market gap.
- **Economic reports**: `Econ` only has dates, no numbers. Theory lists what's coming and, for
  reports already out, how the S&P closed that day. Getting real actual-vs-forecast numbers
  needs a data source the app doesn't have.
- `TheoryData`: about 30 downloads, six at a time, kept 4 minutes in memory; one score a day
  logged in pref `theoryHist`; last summary in `theoryLast` for the front page.
- `TheoryActivity` (button at the top of Market; needs `m_rating`). "Has this score worked?"
  rebuilds the score for each of the last 200 days from only that day's data
  (`Theory.asOf`) and compares it with the S&P's next 1 and 5 days.
- Front page: a Market Theory card under the weather and index strip (same `marketHome`
  switch). Shows the saved reading at once, refreshes if older than 10 minutes.

## v65: Market Theory's extra inputs

`TheoryX.java` (pure, `tools/theory-check/TTheoryX.java`, 43 checks) plus downloads in
`TheoryData` / `MarketData`. **None of the new downloads could be run from the build machine
(no route to these hosts), so each one fails quietly and the screen lists what didn't load
("Didn't load this time, so left out: ..."). If the owner reports one always missing, the
URL or the parsing is the first suspect.**
- Overnight futures: `ES=F`, `NQ=F` 5-minute bars, move since the 3:55 PM New York bar.
- Calendar habits: this weekday's record over the last 52, options-expiration week (third
  Friday; triple witching in Mar/Jun/Sep/Dec), turn of the month.
- Breadth across 100 big stocks (`TheoryX.WIDE`): Yahoo `v8/finance/spark`, 20 tickers a
  request, both known response shapes parsed (`MarketData.spark`). Refetched every 15 min.
- SPY options: Cboe's public delayed chain `cdn.cboe.com/api/global/delayed_quotes/options/
  SPY.json`, scanned as text (`TheoryX.parseChain`), capped at 12 MB. Put/call volume and the
  biggest call strike above / put strike below for expirations within a week. Shown as lines
  to watch and cautions; deliberately not scored. Every 30 min.
- The economy's numbers: FRED keyless CSVs (`TheoryX.FRED`): CPI, core CPI, core PCE, PPI,
  payrolls, unemployment, GDP. Forecasts: ForexFactory's free weekly feed
  `nfs.faireconomy.media/ff_calendar_thisweek.json` (forecast and previous only, no actuals).
  Beat/miss is FRED's number against that forecast, only once FRED holds last month. Every
  4 hours.
- Earnings dates for the seven biggest stocks: Yahoo v7 quote `earningsTimestamp` through
  the existing cookie-and-crumb handshake (`MarketData.earnings`).
- Weights: `Theory.BASE` by part key (`K_*`), multipliers `Theory.MULT` from pref `theoryW`.
  "Tune the weights" (`Theory.tune`): correlation of each rebuildable part with the S&P's
  next 5 days over 200 days, multiplier 1 + 2 x correlation, held to 0.25-2.
- Morning brief (`TheoryBrief`, `TheoryReceiver`, `TheoryJob`): alarm at 9:10 AM New York on
  weekdays starts a network job that reads the market and notifies. Pref `theoryMorn`
  (default on), switch at the bottom of the Market Theory screen.

## v66: volume at bounces and rejections

- `VolRead.java` (pure, `tools/rating-check/TVolRead.java`, 22 checks; preview
  `tools/chart-preview/PrevVol.java`). Finds turns (a high or low with three bars each side),
  and judges the volume there against normal: heavy at 1.5x or more, light at 0.75x or less.
  A turn's volume is its busiest bar of three when any was heavy, otherwise the average.
  Also flags lone bars at 2.5x or more and tests of VWAP.
- Normal volume on intraday charts is **the same time of day on earlier days** (the open and
  close are always busy); with under two earlier days, or on daily charts, the 20 bars before.
- Verdict (`Out.lean`, -100 to 100) feeds the setup rating's Volume group (8 points) and its
  reasons: held above a heavy-volume bounce, under a heavy-volume rejection, broke through
  one, or lost one.
- Chart: indicator bit `FullChart.VOLREAD` ("Volume at bounces and rejections"), switched on
  once for everyone (`fcVolReadSeen`). Tags: B bounce, R rejection, VB/VR VWAP tests, H heavy
  bar; solid = heavy volume, outlined = light, dot = ordinary. Hidden when zoomed far out.
- Rating menu > "Volume read" lists the verdict and the last 14 events in words.
- Regular hours only; indexes have no volume and say so.

## v67: levels and patterns inside the rating, and a game plan

The owner doesn't want more things on the chart: these feed the score, the reasons and one
"game plan" sentence. Nothing new is drawn.
- `Levels.java` (pure, `tools/rating-check/TLevels.java`, 27 checks): support/resistance
  zones (turns within 0.6 bar-sizes merged closest-first, so highs and lows are treated
  alike), rising/falling trendlines through the last two swing lows/highs and whether they
  broke, VWAP anchored at the 120-bar low and high, yesterday's high/low/close and today's
  opening range (intraday), candlestick patterns only where they sit on a level (hammer,
  shooting star, engulfing; inside bar as a note), and the squeeze (Bollinger inside
  Keltner) with a fresh release.
- New weight group 9 "Levels and patterns" (`Rating.W` now has 10 entries; saved weights
  with 9 still load). `Result.gs/gm` hold each group's points and maximum.
- `Rating.plan` now puts the stop just past the support/resistance zone and the target at
  the next zone when that pays 1.5x the risk or more (else 2x).
- `Rating.gamePlan(r)`: one or two sentences (lean, the better entry, stop, first target, or
  "no edge yet: over X / under Y"). Shown at the top of the rating and on scanner rows.
- Track record now ends with "which parts earned their place here" (`Rating.partsLink`:
  each group's own reading against price 5 bars later) and a "Weight by what helped" button
  (`Rating.weightsFrom`, global weights).
- The score rounds away from zero both ways so a mirrored chart gets the mirrored score
  (TRating checks this on 200 random charts).

## v68: S&P 500 heat map, breadth across all 500, volume check

- `Sp500.java`: 503 tickers by sector, generated from the public list (see
  `tools/sp500/README.md`); refresh it a couple of times a year.
- `HeatActivity` (Market screen and Market Theory screen): squarified treemap
  (`Treemap.java`, pure), sectors as blocks, tiles sized by market value raised to 0.6 (so
  the giants don't crowd the rest out) or equal; Today / 5 days / 1 month; tap for numbers
  and the chart. `Heat.java` has the sums and colours. Tests `tools/rating-check/TTreemap.java`
  (13), mock render `tools/chart-preview/PrevHeat.java`.
- `HeatData`: closes via Yahoo spark, 26 requests of 20 tickers; if that feed returns
  nothing and the heat map is open, falls back to one chart request per ticker (slow, with a
  counter). Market values via the v7 quote + crumb, saved a week in pref `heatCaps`; without
  them tiles are equal. **Still never run against the live feeds from the build machine.**
- Market Theory's "breadth across 100 stocks" now uses all 503 through the same cache
  (`TheoryX.WIDE` is no longer downloaded).
- Volume check: Rating menu > Volume read now starts with what share of the official daily
  volume the intraday bars add up to (`VolRead.coverage`). The bar still forming on a live
  chart is no longer judged as heavy or light.

## v69: seven more Market Theory inputs

All in `TheoryX.java`; keys `K_ROTATION`..`K_FED` (11-16) in `Theory.BASE/MULT/K_NAME`.
Tests: `TTheoryX` is now 64 checks. **The new downloads are again unverified against the
live feeds; each fails quietly and is named in the red "didn't load" line.**
- Sector rotation (weight 6): each sector against SPY over 1 and 3 months, sorted into
  leading / improving / fading / lagging; offense minus defense sets the score. Rebuildable
  for the past, so it takes part in tuning and the track record.
- Leaders and laggards: S&P stocks at three-month highs / lows from the 500 already loaded,
  eight strongest and weakest as tappable tickers. Not scored.
- Bonds and credit (6): FRED `T10Y2Y` (yield curve) and `BAMLH0A0HYM2` (junk spread).
- Oil, metals and Bitcoin (5): `CL=F`, `GC=F`, `HG=F`, `BTC-USD`; copper against gold,
  Bitcoin's month, oil shocks either way. Rebuildable for the past.
- Overseas (5, or 2 once New York is open): `^N225`, `^HSI`, `^GDAXI`, `^FTSE`, only
  sessions from the last 22 hours.
- Breadth right now (8): today's 5-minute closes for all 500 (`HeatData.session`, spark
  `range=1d&interval=5m`, 26 requests, only 9:50 AM to 4:05 PM New York, kept 5 minutes).
  Share up from the open and above their plain average price of the day. The feed has no
  volume here, so it is not true VWAP and the screen says so.
- Fed expectations (3): the fed funds future for the month after the next meeting
  (`TheoryX.fedContract`, e.g. `ZQG27.CBT`) against FRED `DFF`; odds assume a quarter-point
  move. Scored only on the week's drift. The contract ticker format is the least certain
  piece here.

## v70: Market Theory scoring rebuilt (three scores, five buckets)

The old score was one weighted average of every part. Problems: it mixed months with hours,
counted breadth five times, read extremes as "more bearish", and shifted when a feed failed.
- **Three scores** (`Out.scores[BIG|WEEK|TODAY]`, `Theory.NONE` when unreadable): big picture
  (weeks to months), this week (days), today (the session, or "Next open" from futures and
  overseas when shut). `Out.score` is the This-week score (history, front page, brief).
- **Five buckets** (`Theory.B_*`, `BUCKET[key]`): trend, breadth, fear/credit/risk appetite,
  economy/news/calendar, the tape. Parts are averaged inside a bucket (weights
  `BASE x MULT x SAYS[key][horizon]`), then buckets combine with fixed shares
  (`Theory.SHARE`). The trend part was split in two: `K_TREND` (long: 200-day, 50 over 200,
  distance from the high) and new `K_SWING` (the daily setup rating).
- **Extremes rule** (`Out.extreme`): VIX 28+ (or VIX over VIX3M) with 20% or fewer stocks over
  their 50-day is a washout; VIX 12.5 or less with 88%+ is overheated. The fear and breadth
  buckets are then capped at -25 / +25 in the This-week score only, and the playbook leads
  with it.
- **Agreement** (`Out.agree/against/agreeOf`): how many of the four non-tape buckets back
  this week's lean.
- **Odds**: `Theory.records(in, 250)` rebuilds the past year once a day
  (`TheoryData.records`, a few seconds, off the main thread) and `Theory.odds` says how
  often the S&P was higher 5 days (This week) and 20 days (Big picture) after days in the
  same band.
- `Out.take` is the one-sentence synthesis; `Out.three` the three scores on a line (front
  page card, morning brief). Saved-summary line gained two fields at the end; old ones still
  parse.
- Tests: `TTheory` 51 checks (bucket double-counting, a failed feed, washout, odds).

## v71: crowd mood meter

- `TheoryX.mood(in, deep)`: the app's own 0 (extreme fear) to 100 (extreme greed) meter.
  Up to eight ingredients, each scaled 0-100 and averaged: S&P against its 125-day average,
  share of S&P stocks over their 50-day, three-month highs minus lows, VIX against its
  50-day and its level, SPY put/call volume, junk against safe bonds (HYG vs LQD), stocks
  against long Treasuries (SPY vs new `TLT` download), Bitcoin's month. Needs three or more.
- Deliberately **not** in the three scores: it measures the crowd, and matters at extremes.
- `Mood.core` is the price-based subset (momentum, VIX, junk, bonds, Bitcoin), which can be
  rebuilt for the past: shown for a week and a month ago, and `Theory.records` now returns a
  third track record (mood band against the S&P 20 days later) for the odds line.
- Screen: a "Crowd mood" card with a half-circle dial (`TheoryActivity.MoodDial`), what the
  reading has usually meant, the past readings, odds, and each ingredient. Also one line on
  the front-page card and in the morning brief.
- Not copied from anyone's index, and no outside sentiment index is downloaded (no public
  feed for the well-known one).

## v72: Peg Pop: bigger maps, shapes in pegs, warm colours, painted backdrops

- **Bigger maps**: `PegBits.SIZE = 0.8` shrinks every piece (pegs, ball, bricks, spacing), so
  about half as many pegs again fit on a board. The screen gives the board thinner margins
  and shorter buttons. Change SIZE to resize everything at once.
- **Pegs can sit together**: `Peg.chain`. Pegs of the same chain may be nearly touching
  (`TIGHT`); between different chains and loose pegs there is always room for the ball.
  Builder helpers: `string` (pegs along any curve), `arc`, `row`, `sprinkle` (a looser fill
  so shapes stand out).
- **Twenty boards** (was eight): added Bullseye, Heart, Spiral, Star, Flower Patch, Rainbow,
  Smiley, Diamonds, Pinwheel, Checkers, Hourglass, Crown, interleaved with the old ones.
- **Colours** (owner wants no blue at night): most pegs golden yellow, the pegs to clear are
  **red** (all on-screen wording changed from "gold" to "red"; code still says gold in
  names like `goldLeft`), second-ball pegs green, the moving bonus pink. Lit pegs go white.
- **Backdrops**: eight painted scenes in warm dark colours (`BoardView.paintScene`), one per
  level in turn, drawn once at half size into a bitmap, with a dark veil for contrast.
- Test: `tools/peg-check/TPeg.java` (361 checks): no overlaps, room for the ball between
  separate shapes, and 120 shots per board all get through (with the game's own unstick
  rule). It also draws every board to a PNG. The backdrops are Android drawing code and were
  not rendered off the phone.

## v73: Peg Pop feel and looks, tall scrolling maps; lockpicking reworked

**Peg Pop** (owner: "feels like shit": ball too heavy, not bouncy, wants denser and bigger)
- Physics: `GRAVITY` 1.75 -> 1.2, launch `SPEED` 1.2 -> 1.0, `PEG_BOUNCE` 0.8 -> 0.86, and a
  peg now always bounces the ball (only bricks go dead under a gentle touch, for ramps).
  Pegs themselves are fixed; they swell for a moment when hit (`Peg.pop`, drawing only).
- Packed pegs sit one ball-width apart plus 16% (`SPACING`), down from about 32%.
- **Tall maps**: the map is `BoardView.TALL` (1.8) screens high and carries two patterns, the
  level's own over a second one (`PegBits.build` splits when h >= 2.2; `lowerName`). The
  view follows the lowest ball (`camY`), returns to the cannon after the shot, and the
  **Look** button steps it down the map for planning. Touch-to-aim accounts for the scroll.
  More pegs to clear (up to 36), four green pegs, 12 balls a level, shot time limit 120 s.
- Held arrows speed up to 8x over about a second and a half; a tap is still a fine nudge.
- Looks: sparks off every hit, a streak behind the ball, points floating up from scoring
  pegs, cleared pegs shrink away, red and pink pegs breathe a glow, a frame round the board.
- `TPeg` (461 checks) now tests the tall maps; a simulated shot lights about 60 pegs and
  lasts 20-25 s, which may need trimming once the owner has played it.

**Lockpicking** (owner: "sucks bad"). `LockPick` + `CasinoActivity.LockView`:
- The stiff pin turns amber while you push it, springy ones dim after they spring back, the
  shear line is drawn bright, and a pin in the gap glows green.
- Wider gap (`tol` 0.085-0.14), a longer finger slide for the same lift, and a pin held in
  the gap sets by itself after `LockPick.HOLD` (0.3 s); letting go there still sets it too.
- Pushing too far no longer jams the whole lock: that pin drops and the last set pin drops
  with it (`slip`). Pick-snap chance 35% -> 15%. "Let off pressure" became "Start over".
- Test: `tools/lock-check/TLock.java` (51 checks).

## v74: Peg Pop levels rebuilt for the tall map

- **Maps are designed for the tall board.** `PegBits.build`: every third level is one design
  drawn top to bottom (`MEGA_NAMES`, ten of them: Snake, Double Helix, Cascade, Pillars,
  Chain of Rings, Lightning, Fish Scales, Garden, Honeycomb, Staircase); the others stack
  **three** patterns in zones about as tall as the board is wide (`zones(lvl)`), so shapes
  fill their zone instead of floating in filler. 36 different maps in the first 39 levels.
  `PegBits.title(lvl, h)` names the map.
- **Straight-sided shapes**: `Builder.polygon(cx, cy, r, sides, turn, openMask, doorMask)`.
  New patterns: Hexagons, Triangles, Boxes, Octagon, Shape Parade, Crosses (26 patterns).
  Any shape that would hold the ball like a cup gets a doorway in its bottom side.
- **Studs on the walls** (`Builder.studs`, `Peg.wall`): pegs sunk most of the way into both
  walls all the way down, out of step left and right.
- **Flat pegs bounce** (owner asked): `BRICK_BOUNCE` 0.5 -> 0.78, and a brick only goes dead
  under a touch slower than 0.07 (was 0.2).
- **Three balls a map** (owner asked): `BALLS = 3`, 6 to 12 red pegs to clear instead of up to
  36, five green pegs, and lighting `BIG_SHOT` (85) pegs with one ball gives the ball back
  (about 28% of unaimed shots in the simulation), on top of the bucket.
- **Backdrops repainted brighter** (owner: "dull"): sunset, canyon, embers, forest, dunes,
  lava, lanterns, striped sun, in saturated warm colours and greens, still no blue. The veil
  over them went from 40% to 22% black and every peg has a dark rim instead.
- `TPeg` now builds 39 levels at four heights (1056 checks). Unaimed shots light about 1.4
  red pegs each, so clearing a map with three balls takes aiming and free balls.

## v75: volume tags off the chart, turn arrows, Peg Pop moves on, crash note

Asked for: the B and R volume numbers were in the way and Yahoo's volume isn't good enough
to trust; Peg Pop's side pegs were off the screen and maps were near impossible to clear
("after 3 balls let me go to next map"); and the app closed with "this app has a bug".

- **Volume tags**: switched off once for everyone (pref `fcVolTagsOff`); still in Indicators
  if wanted. The volume read no longer counts toward the setup rating or its reasons
  (it still marks heavy-volume zones inside `Levels`). The words version stays in the
  Rating menu.
- **Turn arrows** (`Turns.java`, pure, indicator bit `TURNS=128`, OFF by default): a small
  triangle under a possible bottom or over a possible top, price only. Needs all three on one
  bar: 1.5 ATR or more from the 20 average, RSI past 35/65 and turning, close beyond the
  prior bar's high/low. Rating menu has show/hide plus how the arrows did on that chart 5 and
  10 bars later. On random walks about 3 bars in 100 get one, and they have no edge there:
  don't oversell them.
- **Peg Pop**: wall pegs now sit fully on the board with a ball-wide gap to the wall
  (`Builder.studs`, inset `BALL_R*2*1.15 + PEG_R`). Out of balls now asks "Next map" (keep
  score, 3 fresh balls) or "Finish" (bank it) in `outOfBalls()`; clearing a map is a bonus,
  not a must.
- **Crash**: cause unknown (no report detail). `CrashNote` saves the stack trace of any
  crash; the front page shows a red card next launch with Copy / Clear. Ask the user to paste
  it. Hardened meanwhile: `Rating.rate`, `VolRead.read`, `Levels.read`, `Theory.read`,
  `TheoryData.get/records` and the fetch tasks catch Throwable; `Rating.window` and
  `VolRead.relVol` cope with a volume array shorter than the prices (was an
  ArrayIndexOutOfBounds waiting to happen).
- Checks: `tools/rating-check/TTurns` (new), TPeg now checks every piece is wholly on the
  board. All other harnesses pass.

## v76: volume back in the setup rating

v75 took the volume read out of the setup rating score. The user never asked for that: they
only wanted the B/R tags off the chart. Put back exactly as it was (8 points in the Volume
group, plus its reasons). Tags stay off the chart. Lesson: do what was asked, don't remove
inputs on my own say-so. Market Theory's volume inputs were never touched.

## v77: ten more reads in Market Theory

Asked for: "get em all done" (the ten ideas offered). All are in `TheoryMore.java` (pure,
`tools/theory-check/TTheoryMore`), shown as their own cards under "Lines to watch". **None of
them moves the three scores**: each is a second opinion. `Theory.Out.more` holds the cards.

1. Days like today: `TheoryMore.analogs` on the rows `Theory.records(in, days, keep)` now
   keeps (week score, big score, mood per past day). Shown under the odds text.
2. Options levels for SPY: `TheoryX.Opt` gained `move0/exp0`, `moveW/expW` (at-the-money call
   plus put from the chain's bid/ask) and the top three call/put strikes by open interest.
3. Warning signs: when the S&P is within 1% of a three-month high or low, checks equal-weight,
   Russell, junk bonds, Nasdaq, chips and breadth for not confirming.
4. Heavy selling/buying days: index down/up 0.2%+ on more volume than the day before, last 25
   sessions (daily index volume; SPY stands in if the index has none).
5. New highs against new lows across the 503, with a ten-day trail. **Three-month window**,
   because that's what the heat map's download holds; it switches to 52-week by itself if
   that download is ever made a year long (not done: unverified feed, didn't risk it).
6. Up volume against down volume: needs `MarketData.quotes()` (Yahoo v7 quote, 11 requests,
   kept 20 min in `TheoryData.quote`, `In.quote`). Unverified live. Missing shows in the red
   line as "today's volume and earnings by stock".
7. The gap: today's open against the prior close on SPY (or what ES points to before the
   open) and how same-size gaps in the two years loaded played out.
8. Chip stocks: SMH (new daily fetch, `In.smh`) against SPY.
9. Earnings scoreboard: uses `earningsTimestamp` from the same quote feed plus the 503
   closes; reaction = first session after the report. Dates can be off by a day.
10. Morning call graded: `TheoryData.keepCall` saves the first reading between 4 and 11 AM NY
    (pref `theoryCalls`: ymd, Today score, SPY price); `TheoryMore.grade` marks it after the
    close. Only counts mornings the user (or the 9:10 brief) actually loads Market Theory.

## v78: tidy-up only

User asked to keep the code organized. `TheoryMore.read` now builds its cards through one
small `card(k, in)` switch instead of eight copied try/catch blocks. No behaviour change.
House rules that keep it tidy: one pure-Java class per feature with a matching check under
`tools/`, Android screens only draw, and every release gets a section here.

## v79: Peg Pop overhaul (score game, bumpers, rails, movers, Precision Aim, effects)

Asked for, over several messages: twice the reds and a rare, huge clear bonus; the ball
keeps going down the sides; curves and slanted lines of round pegs should let the ball roll;
packed bunches of pegs are "stupid", replace with bumpers that shoot the ball up; moving
targets; a Precision Aim tool earned by score; much better lit-peg effects and bucket.

Engine (`PegBits`, checks in `tools/peg-check/TPeg`, numbers from `tools/peg-check/PegStats`):
- **Reds**: `min(24, 12 + 2*(lvl/3))`. Clear bonus 500,000 + 50,000 a ball (`PegsActivity`).
  In 180 simulated unaimed games no map was cleared: about 12 of 20 reds are left.
- **Sides**: walls are bumpers (`WALL_KICK`), fixed slanted **kickers** on the walls
  (`Builder.kickers`, laid first so patterns form round them), studs now touch the wall
  (no channel behind them). Measured: time near a wall 23.8% to 20.8%, balls leaving by a
  wall 33.5% to 26.9%. A modest change, not a cure; the ball was already spread evenly.
- **Rails**: `rails()` links neighbours in a tight chain (`Peg.rail/railFrom`); the ball
  collides with the smooth capsule between them, and a shallow hit (`ROLL_ANGLE`) barely
  bounces, so it rolls down a slanted line or round the inside of a curve. Square hits still
  bounce. Rails skip pegs that are `gone`, so anything removing pegs must set it
  (`PegBits.clear` does).
- **Lively pegs**: a square hit never leaves slower than `PEG_KICK`.
- **Bumpers** (`Peg.bumper`, fixed): `Builder.fill` no longer packs a grid; it places
  bumpers with loose pegs between. Fire up and toward the middle at `BUMPER_KICK`, at most
  `BUMPER_SHOTS` a shot (`rearm()` each shot), 50 x multiplier a fire. The aim trace
  (hits == null) doesn't use them up.
- **Moving targets**: `slider()` puts a row of four in each lane between zones (zoned maps
  only, not the whole-map designs), each row carries a red. `animate(pegs, t)` moves them;
  the lane is 0.11 tall so nothing can pinch the ball.
- **Precision Aim**: one per 30,000 points (max three at once from one shot). Aim+ button;
  armed, the shot is free and the aim line follows about four seconds of bounces. With
  moving targets or bumpers in the way the line is a guide, not a promise.
- **Looks**: additive glow + turning rays on lit pegs, shockwave rings, streak sparks, a red
  flash, "N PEGS!" call-outs, brass bucket with glowing mouth. Canvas work, **not seen on a
  device**; if it stutters, the additive glow per lit peg is the first thing to cut.

## v80: Peg Pop: exact Precision Aim, slower fall, turning shapes, bucket ramps, random start

Asked for: Precision Aim accurate for 3 or 4 bounces (it was "squiggle lines" off the real
path); ball still sinks too fast; more animations, patterns included; pegs as a weak bumper;
a tiny ramp each side of the bucket; start on a random map each time.

- **Exact aim**: the game now runs on one fixed step (`PegBits.STEP` = 0.002 s, accumulator
  `owed` in `onDraw`) instead of frame-sized steps, and `drawAim` steps the very same way
  (clock, bucket, movers, ramps, bumpers via a no-op `Hits`, then `rearm`). TPeg checks the
  same shot stepped twice ends in the same place to the last digit. While Precision Aim is
  armed everything on the map holds still, so the line stays true; it draws a solid line
  through four bounces with a ring at each. **Any change to the order of work in `advance`
  must be mirrored in `drawAim`** or the line goes wrong again.
- **Fall**: `GRAVITY` 1.2 to 1.0. Pegs: `PEG_KICK` 0.34 plus `PEG_LIFT` 0.03 (a small pop
  up on square hits). 0.4 / 0.06 was tried and was too much (73% of test shots lit 85+).
- **Turning shapes**: `Peg.ox/oy/orad/oang/ospeed`; `Builder.spin` turns arcs (ring chain,
  bullseye inner rings, shape parade circle) and every `polygon()` tries `spinSince`. A shape
  only turns if the whole band it sweeps is clear (`SPINS` holds the tracks; `peg()` and
  `bumper()` refuse to build on one). 17 of the first 39 maps have something turning.
  A ripple also runs down the pegs every few seconds (drawing only).
- **Bucket ramps**: two fixed bricks in the peg list (`ramp[]`, `placeRamps()`), put away
  during the bonus slots. `BoardView.build` adds them after `PegBits.build`.
- **Random start**: `mapShift` (0 to 38) picked in `newGame`; `PegBits.build(lvl, map, ...)`
  takes the layout from `map` and the red count from `lvl`.
- Test games (unaimed): 64 pegs a shot, 32 s a shot (was 26: slower fall), 21% of shots
  light 85+, no map cleared in 180 games.

## v81: Peg Pop: brighter ball, timed peg pop-off, no bumper ping-pong, harder hits

Asked for: ball easier to see; no spinning lines on lit yellow pegs; a better glow while
lit pegs wait to go; they sit glowing too long; the ball bats between two bumpers for ages;
a fast ball gets a "weak ass bounce" off pegs and bumpers.

- **Ball**: near-white with a dark edge, an additive white halo and a brighter trail.
- **Lit pegs** pop off by themselves `PegBits.LIT_SECONDS` (1.6 s) after being lit, mid-shot
  (`Peg.litAt`, `expireLit()` in `advance`, `PegBits.expire` for the tools). The engine now
  skips `gone` pegs. `drawAim` mirrors this (`traceLit`, `traceClock`) so Precision Aim stays
  exact. Glow: slow breathing, shrinks as time runs out, with a ring closing in like a fuse.
  Rays removed on yellow only (asked for yellow); reds, greens and pink keep them.
- **Bumpers**: `Ball.bumperRun` counts kicks in a row; after two, bumpers are soft until
  the ball touches a peg or wall. Kick speed is `max(BUMPER_KICK, 0.95 x speed in)`, capped
  at `BUMPER_TOP` 1.9.
- **Hard hits**: bounce rises by up to 0.12 above 0.7 speed into the surface (a 1.8 hit
  keeps about all its speed; never more). `Ball.impact` scales the sparks, ring and peg jump.
- Test games: 30 s a shot (was 32), unstick rules fired 217 times in 540 shots (was 703).

## v82: Peg Pop: ball colours, one-piece bucket, dark backdrops, five ball-run maps

Asked for: ball too white (yellowish tint or a choice of colours); the bucket's ramps look
like loose pegs, make the bucket look built with them; some backdrop details look like part
of the map; backdrops can be dark, not all sunrises; new maps that show the ball off.

- **Ball colour**: Cream (default), Gold, Orange, Lime, Pink. How > "Ball colour". Pref
  `pegBall`; `BoardView.ballColour()` builds the shade, halo tint and trail colour.
- **Bucket**: the ramp pieces are still two fixed bricks for the physics, but `drawPiece`
  skips them and `drawBucket` draws brass lips along the same lines, joined to the body.
- **Backdrops**: removed everything small and round or leaf-like (ember dots, forest leaves,
  small lantern lights), which read as pegs. Four dark scenes added (night ridge, cave, coals,
  night woods); `THEME_ORDER` alternates dark and bright. No blue.
- **Five whole-map designs** (`MEGA_NAMES` now 15, new ones first in the rotation): Marble
  Run (long slanted rails), Half Pipes (bowls with a gap at the bottom), Ski Jumps (rails
  that curl up at the end), Pinball Alley (lanes, bumper triangles, feeders), Loop the Loop
  (turning rings with two openings). They use `dust()` (thin loose pegs) so the rails stay
  clear. Starting map is random over 45.

## v83: free roam: doorway flicker fixed, street life, odd jobs and standing

Asked for: free roam (the 3D city, "Walk the casino") lacks life and purpose; and doorways
without doors flicker.

**Flicker, two causes, both fixed:**
- The camera treated the next room as a wall (`regionAt(px, pz) != reg`), so it snapped from
  4.6 m to 0.6 m behind your head every time you crossed a room's edge, and back out again.
  Now each point along the camera's line is held to its own room's ceiling (`headroom()`),
  the camera ducks under a doorway's top instead of pulling in, and its height eases
  (`camYNow`). Same fix in `aimEye`. Check: `tools/claude-mode/TCam` (was 12 pops, now 0).
- The brass frame on the casino's entrance had faces lying exactly on the wall's end faces
  (and 1,685 faces city-wide lay exactly on another). `Mesh.settle()` runs at build and lifts
  each later-built coplanar face 3 mm along its normal. Check: `TFlicker`. **`ZF` over-counts**
  (it assumes every 6 vertices are a quad; triangles knock it out of step): trust TFlicker.

**Street life and purpose (`CasinoLife.java`, pure; `world.life`; check `TLife`):**
- Odd jobs offer themselves about every 15 to 30 s while nothing else is going on (no
  contract, alarm, stars, range round) and lapse if ignored. Gold marker, light column and
  plate in the world, gold dot on minimap and map, gold line at the top of the screen
  (the contract's red one wins if both).
  - **Package**: pick up at one of 20 named stops (`STOPS`), deliver to another against a
    clock; +25% if fast, half if late, dropped 150 s after the deadline.
  - **Taxi fares**: only while driving a taxi; a waving passenger at the stop, tip unless the
    car took more than 12 damage; next fare comes within seconds.
  - **Dropped wallet**: pick it up, hand it back for a tip and +3 standing, or keep it
    (more coupons, -2 standing).
- **Standing** (`life.rep`, Prefs `cityRep`): Stranger, Familiar face, Regular, Local hero,
  Big shot, Legend of the Strip at 0/10/30/70/150/300. +8% job pay per rank. Shown in the
  Contracts title and in each job's toast.
- Passers-by stop and talk to each other (`chatT/chatWith`), and say hello as you pass, with
  different lines as your standing rises.
- More people outdoors (17 to 37 wanderers). To pay for it: wanderers farther than
  `ASLEEP` 66 m stand still, and only two wanderers may work out a route per frame
  (`pathsThisFrame`; staff, guards, cops and fighters never wait). Update cost on the build
  machine went from about 0.9 to 1.3 ms a frame.
- Test bot numbers (walks at 4.2 m/s with doors unlocked, so better than a person): about
  4,000 coupons in 25 min on foot; 25 fares in 10 min in a cab.
- Not seen on a phone: how the light column looks, whether offers come too often, frame rate.

## v84: sliding doors and a welcome sign on the casino

Asked for: sliding doors on the casino entrance and a sign reading "welcome to the fucking
casino" (the owner's wording, on his own game).

- `CasinoWorld.entryOpen` / `updateEntry` / `drawEntry`: two glass panels in brass frames
  across the front doorway. They open in about 0.3 s for anyone (you or a passer-by) within
  3.6 m and slide into the wall; they have no collision, so nothing ever waits for them.
- Sign 35 `CasinoArt.WELCOME`, standing on the front edge of the awning under THE GILDED ACE
  (`CasinoPlaces`, with a dark backing box).

## v85: Lucky Pawn's counter crashed the app

The crash note (v75) did its job: the user pasted
`ArrayIndexOutOfBoundsException: length=8; index=8 at CasinoActivity.addStoreItems`.
`world.worn` has one place per clothing slot (8); gear items (pro lockpicks, duffel) have
slot `GEAR` = 8, and `addStoreItems` read `worn[it.slot]` for every item. So opening Lucky
Pawn's shop crashed every time since gear was added. Guarded there and in the wardrobe list.
This may also have been the "app has a bug" crash reported before v75.

## Ideas not built yet
- Queued (user asked): a real fight system (melee: blocks, combos, fighters who fight
  back); pool and arm wrestling at The Last Call; also offered taxi fares,
  street races, vigilante, valet, stunt jumps, darts. User asked for a strip club: declined
  (offered a goofy nightclub instead; no answer yet).

- Fan sounds: the v21 "Real fan" recording is mostly 60 Hz hum, inaudible on a phone
  speaker. Six phone-friendly fan samples were made (box, window, AC, purifier,
  oscillating, CC0 ceiling-fan recording from localhostnick/-open-sleep-sounds); waiting
  on the owner's pick to build them in.

- Backup and restore of points, unlocks and stats (recommended next).
- Daily brain workout, achievements wall, sleep log, habit tracker.
- Home-screen widget.
- Slot bonus rounds; pass-and-play two-player mode.
- Themed trivia packs; more Expert trivia (it's the smallest pool).
- Multiplayer online would need a paid server; a real AI chatbot needs a paid key.
- Publishing on the Play Store ($25, plus a testing period).

## Notes for Claude

- The workspace has no Android SDK and no network installs, so builds only happen
  on GitHub. Check syntax locally with `javac -proc:none` and ignore the
  missing-Android-class errors.
- Edit with small Python patch scripts that assert each match. Files hold real
  characters like `•`, not `•` escapes, so match on those.
- After pushing, poll `gh api repos/BenjurmanConstruction/ass/actions/runs`.
