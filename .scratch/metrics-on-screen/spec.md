# Spec: the Metrics display

Status: resolved

Vocabulary: `GLOSSARY.md` (**Metrics display**, **Dock**, **Operation**, **Build**, **Runtime**, **Player**). Decisions on record: ADR 0002 (hooks before patches, the touchpoints ledger). It builds on v1's spec, `.scratch/whiterecomp-android/spec.md`. The owner's answers behind it: `.scratch/whiterecomp-android/decisions-2026-12-23-metrics-second-screen-mods.md`. The model is peanuts-native's overlay, whose exact names and choices are taken over where nothing else is said here.

## Problem Statement

The **Dock** shows me the game's frame rate and my handheld's numbers, but only while it is open, and it covers part of the game then. I can't watch them while I play: whether a battle drops frames, how smooth the game really is, how warm the handheld gets over an hour, or what a graphics option costs at the moment I need to see it. The Dock also leaves out what tells me why a game is slow, such as how busy the graphics chip is. peanuts-native shows all of that over the running game, with as much or as little detail as I want. I had pictured the same here from the start.

## Solution

A **Metrics display**: the game's frame rate and the device's numbers over the running game, all the time, in a corner I choose.

- Two styles: a **table** of rows, or a **pill**, one short line
- Four levels: **Minimal**, **Normal**, **Full**, and **Custom**, where I pick each item
- I pick its place and its size
- I change it on the options page, in the Launcher or in the Dock while I play, or step through the levels with a button of my choice
- It is off until I switch it on, takes no touches and no buttons, and doesn't cost the game frames

What each level shows:

| | Minimal | Normal | Full |
|---|---|---|---|
| **Table** | FPS, graph | and 1% low, frame time, temperature, power, battery | and GPU, CPU clocks, memory, driver |
| **Pill** | FPS | and temperature | and graph, 1% low, battery, power, memory |

How they look, with made-up numbers:

```
TABLE Minimal    TABLE Normal       TABLE Full
FPS       60     FPS          60    FPS                60
▂▂▂▅▂▂▂▂▂▂▂▂     ▂▂▂▅▂▂▂▂▂▂▂▂▂▂    ▂▂▂▅▂▂▂▂▂▂▂▂▂▂▂▂▂▂▂
                 1% low       52    1% low             52
                 Frame   16.7 ms    Frame         16.7 ms
                 Temp      68 °C    GPU      87 % 680 MHz
                 Power     7.4 W    CPU    3.0 · 2.4 GHz
                 Battery    81 %    Temp            68 °C
                                    Power           7.4 W
                                    Battery          81 %
                                    Game           4.3 GB
                                    Memory  9.8 / 14.7 GB
                                    Turnip

PILL Minimal  ( 60 FPS )
PILL Normal   ( 60 FPS   68 °C )
PILL Full     ( 60 FPS ▂▂▅▂  1% low 52   68 °C   81 %  7.4 W   9.8 GB )
```

## User Stories

### Seeing the numbers while I play

1. As a Player, I want the frame rate over the running game all the time, so that I see how it runs without opening anything.
2. As a Player, I want a graph with a bar for each frame, so that I see a hitch that an average hides.
3. As a Player, I want the 1% low, so that I know how bad the worst moments are and not only the average.
4. As a Player, I want the frame time in milliseconds, so that I can compare small differences between settings.
5. As a Player, I want the chip's temperature, the battery's level and the power draw, so that I can judge heat and how long I can go on.
6. As a Player, I want the graphics chip's load and clock, so that I know whether a graphics option would help at all.
7. As a Player, I want the processor's clocks, so that I see when the device holds itself back.
8. As a Player, I want the memory the game uses and what the device has left, so that I know when it gets tight.
9. As a Player, I want the graphics driver's name, so that I can tell which one I'm comparing.
10. As a Player, I want a number that goes bad to change its color, so that I notice it without reading.
11. As a Player with the pill, I want temperature, battery or memory to appear when one of them reaches a warning, even at a level that leaves it out, so that a short line still warns me. In Custom, what I switched off stays off (the owner, 2026-12-23).
12. As a Player, I want an item my device doesn't give left out, so that I never read a wrong or an empty number.
13. As a Player whose game stands still, I want the frame rate to fall rather than keep its last good number, so that the display tells the truth.

### Choosing what I see

14. As a Player, I want to choose between a table and a one-line pill, so that it suits my screen and my taste.
15. As a Player, I want the levels Minimal, Normal and Full, so that I get a sensible set with one choice.
16. As a Player, I want Custom, with a switch for each item, so that I see exactly what I care about.
17. As a Player who picks Custom, I want it to begin with what I saw before, so that I only change what I want.
18. As a Player, I want to put it at the top or bottom, left, middle or right, so that it covers nothing I need.
19. As a Player, I want to make it smaller or larger, so that I can read it on a small screen or keep it out of the way.
20. As a Player, I want to see on the options page what my choice looks like, so that I needn't start the game or close the Dock to find out.
21. As a Player, I want it off until I switch it on, so that a new game shows only the game.
22. As a Player, I want my choice kept for the next game, so that I set it once.

### Changing it while I play

23. As a Player, I want the same choices on the Dock's options page, taking effect at once, so that I can change it where I use it.
24. As a Player, I want to give a button the job of stepping through off, Minimal, Normal and Full, so that I can look and put it away without opening the Dock.
25. As a Player with extra buttons on my handheld, I want that job to go on one of those, so that no game button is lost.
26. As a Player who uses Custom, I want the button to switch my own set off and bring me into the steps from there, so that a press never destroys what I picked.

### Staying out of the way

27. As a Player, I want touches to go through it to the game and its on-screen buttons, so that it never blocks a press.
28. As a Player, I want my controller to stay with the game, so that showing numbers changes nothing about playing.
29. As a Player, I want it to stay clear of the screen's rounded corners and cutouts, so that nothing is cut off.
30. As a Player, I want its width to stay steady while the numbers change, so that it doesn't jitter in the corner of my eye.
31. As a Player, I want it to go with the game when I press Home and come back with it, so that it never lies over another app.
32. As a Player who pauses in the Dock, I want the frame numbers to stay as they were, so that the pause doesn't look like a hitch.
33. As a Player, I want it readable over bright and dark scenes, so that I can read it in the snow and in a cave.

### What it costs

34. As a Player, I want the game to run as fast with it as without it, so that the display doesn't change what it measures.
35. As a Player who has it off, I want it to cost nothing, so that I don't pay for something I don't use.
36. As a Player with a game Built before this came, I want the game to go on working and Home to say that a new Build brings the rest, so that nothing breaks.

### The fork owner

37. As the fork owner, I want its cost measured on a handheld before the way of drawing is settled, so that we build the one that doesn't cost frames.
38. As the fork owner, I want the numbers to agree with the Runtime's own log and with the Dock, so that Players can trust and report them.
39. As the fork owner, I want what each level shows decided in the core, so that a second screen's metrics page can use the same later.

## Implementation Decisions

### What is decided in the core

- **A new core module decides what the display says.** Given the readings, the frames and the Player's choice (style, level, own items), it gives the items to draw in order, each with its label, its value and one of three states: fine, warning, bad. The shell draws them and decides nothing. The Dock's lines and the second screen's metrics page, later, read from the same readings.
- **The items** are: frame rate, graph, 1% low, frame time, GPU, CPU clocks, temperature, power, battery, memory, driver. Each can be switched by itself in Custom.
- **Frame rate and frame time** are over the last second and by the game's clock, as in the Dock, so the two agree. A frame that is late counts before it is there.
- **The graph and the 1% low** are over the last 512 frames, or as many as there are. The 1% low is the frame rate at the frame time that 99 of 100 frames stay under. It shows once there are enough frames for it to mean something. Bars longer than 1.15 times the middle frame time are a warning, from twice on they are bad. A pause in the Dock is no frame.
- **The other states:** temperature (the hottest sensor) from 100 and 108 °C (peanuts-native's 70 and 80, moved by what both handhelds show in this game, ticket 46); and as peanuts-native has them, the battery's own temperature from 42 and 45 °C, memory from 85 % used or when Android calls it low. Limits are looked at once on both handhelds in play. If a device is always past one in this game, it moves, so that a warning means something.
- **GPU** is the load in percent and the clock. peanuts-native also has the GPU's time for each frame; the Runtime measures that only in its makers' own builds, so it is left out.
- **CPU clocks** are the Dock's: the fastest core of each kind. peanuts-native shows how far the device has capped the clock instead, which says less without knowing it.
- **Power** says "Plugged in" in the table while a charger is in, as in the Dock, and is left out of the pill then.
- **Memory** is the game's own and the device's; in the pill, the device's alone.
- **The driver** is the one the game really runs on, by the Runtime's own word, not the one picked in Options.
- **A reading the device refuses** leaves its item out, in every level. That is no error and isn't said.

### The choice and where it is kept

- **A group of its own on the options page,** "Metrics on screen", which the Launcher and the Dock both show: Show (off, Minimal, Normal, Full, Custom), Style, Items (with Custom alone), Place, Size (75 to 200 %). All of it takes effect at once in a running game. In the Dock it is a page of its own, behind "Metrics" on the first page, between Pause and Options (the owner, 2026-12-23, after trying it), and not on the Options page there.
- **A sample on that page** shows the present choice with made-up numbers, drawn by the same View as the display.
- **By default** it is off. Switched on, it is a table, at the top right, at 100 %.
- **It is kept with the other options,** in lines of the fork's own that the Runtime passes over, as the buttons' line is.
- **A new Operation,** "Metrics on screen", in a group of the App's own on the Buttons page, with no button at first. Each press goes one on: off, Minimal, Normal, Full, off. From Custom it goes to off, and Custom's items stay as they were. The new level is kept like one picked on the page.

### How it is drawn

- **Two ways, and a measurement decides:**
  1. **A window of its own over the game,** as the Dock is one, that takes neither touches nor the focus. It is simple and all in the App. peanuts-native left this way because a second picture that changes all the time cost a game frames when the graphics chip was the limit
  2. **In the game's own picture,** by a fork-owned hook: the App paints the text into a small bitmap when it changes, and the hook puts it into each frame before it is shown. It costs one small draw. The Runtime puts its own notes and touch controls there, but by functions that can't be wrapped from outside, so the hook would have to go in where the Runtime gets its Vulkan functions
- **The first ticket builds the window and measures it** at Full with the graph, in a scene where the graphics chip is the limit, against the display switched off. If the two differ by no more than two runs without it do, the window stays. If not, the hook is built. Both take the same content from the core, so nothing else changes.
- **How often:** numbers twice a second, the slow ones (temperature, battery) every two seconds. The graph has every frame in it, and moves twelve times a second in a window (the owner, 2026-12-23; four times at first), with each frame when drawn by the hook. It is redrawn only when something changed.
- **It stands clear** of rounded corners and cutouts, and its width only grows while a game runs. The text lies on a dark, see-through ground.
- **It lies under the Dock,** and over the picture's black bars where there are any. The Runtime's short notes come at the top left, which is why that isn't the default place.
- **Off means off:** no window, no thread, nothing read. The game's side writes down each frame's time as it does now.
- **It belongs to the game's process and goes with its window:** gone on Home, back with the game, never over another app or the Launcher.

### The hook

- **The hook that times the frames** already keeps the last 1024. It gets one more native call, for the frame times of the last 512, beside the one the Dock uses.
- **The buttons' hook** gets the new Operation and tells the App about a press, in the way the Dock's opening does.
- **Both mean a new Build.** With a game Built before, the display works without the graph and the 1% low, the button does nothing, and Home says that the Build is out of date, as it does today.
- **Every new reliance** on the Runtime gets its row in the touchpoints ledger, and the graphics chip's files theirs in the Android constraints.

## Testing Decisions

- **A good test checks external behaviour only:** what the core gives for some readings and a choice, not how it gets there.
- **The seams are the two there are. No new one.**
- **Seam 1, the core behind its ports (JVM tests):**
  - what each style and level shows, in order, and what Custom shows
  - a reading that is missing, for every item
  - the 1% low and the graph from given frame times: a steady game, one hitch, few frames, a game that stands still, a pause
  - each state at its limits, and the pill's warning at a level that leaves the item out
  - the steps of the button, from every level and from Custom
  - the choice written and read back, with an unknown value in the file
- **Seam 2, the handhelds:**
  - the hooks' own tests, in seconds, as the present ones have: the frame times with a pause in them, and the button's press
  - the cost, once for each way of drawing that is built, with the frames check there is: both orders, and the warmer device in mind
  - the frame rate beside the Runtime's own log lines in one stretch of play, within 0.5 fps, as the Dock's was checked
  - by eye: both styles, each level, all six places, the smallest and largest size, on the Nova's 1280x960 and the Thor Max's 1920x1080, over a bright and a dark scene; the Dock over it; Home and back; the on-screen buttons under it
- **Prior art:** the core's tests of the Dock's numbers, the options and the buttons; the hooks' tests and the frames check among the device checks.

## Out of Scope

- The second screen: its metrics page, and hiding this display while that page is up. They belong to the Companion's spec; the core's part here is made so that it can use it.
- peanuts-native's plain text style, its dot for throttling, its build tag and the GPU's time for a frame.
- Any change to the Dock's own numbers.
- Metrics in the Launcher, during a Build or a download.
- Recording numbers over time, or sharing them. The log has the frame rate every 30 seconds already.
- A setting for how see-through it is, for colors, or for the limits of the warnings.
- Making the game faster.

## Further Notes

**Read before building:** `peanuts-native-metrics-and-screens.md` in `%LOCALAPPDATA%\whiterecomp\research-2026-12-23` on the owner's PC, outside the repo: every level, where each number comes from, and how it is drawn, with file and line.

**Settled while writing this, for the owner to look over:**

1. The options page has the choices, in the Launcher and in the Dock; the Dock's first page gets no new line or button. **Changed by the owner on 2026-12-23:** they are behind a button of their own there, "Metrics"
2. The page shows a sample of the display, because the Dock covers the default corner while you choose
3. From Custom, the button goes to off and then through the fixed levels. Custom is picked again on the page
4. CPU shows clocks, not a cap in percent; the GPU's time for a frame is left out
5. On at the top right as a table when first switched on
6. In a window, the graph moves twelve times a second, not with every frame. If that looks poor, the other way of drawing is worth building for it alone

**Found out for this, on 2026-12-23.** As the App's user, over adb, both handhelds gave the graphics chip's load, clock and highest clock (an Adreno 740, up to 680 MHz) from the kernel's files. Neither device enforces Android's strict rules, so another device may refuse them, and then the item is left out. Whether the App itself reads them the same way is to be seen in the first ticket.

**License.** peanuts-native is GPL-3.0-or-later like the App, so its overlay's code may be taken over with its notice. Its companion runtime stays private, and nothing is taken from there.

**Order.** The owner wants the Saves tickets (26 to 34) first. Nothing here depends on them, and only the options and buttons pages are touched by both. The tickets are 45 to 50, in `issues/` beside this file. Ticket 47, drawing into the game's own picture, is built only if the measurements in 45 and 46 ask for it, or the owner finds the graph too choppy; a run over this spec is complete without it otherwise.

**Replaces in v1's spec:** "metrics drawn inside the game's own frame" being out of scope.
