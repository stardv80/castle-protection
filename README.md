# Castle Protection

A 1:1 (hot-seat) turn-based medieval strategy game on a hexagonal battlefield.
Pure Java + Android framework, no third-party libraries.

| Spec            | Value                                                     |
|-----------------|-----------------------------------------------------------|
| Gradle          | 6.8.1 (wrapper included), Android Gradle Plugin 4.1.3     |
| SDK             | min 21, target / compile 28                               |
| Repositories    | `google()`, `mavenCentral()`                              |
| JDK for Gradle  | 8 or 11 (Gradle 6.8.1 does not run on JDK 16+)            |
| Orientation     | `sensorLandscape`                                         |

## Build & run

Open the folder in Android Studio, or:

```
gradlew assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk
gradlew installDebug         # install on a connected device / emulator
gradlew test                 # JVM tests of the game rules
```

## How to play

1. **Deploy** - Blue drags units from the side panel (swipe the item left) onto the shaded hexes
   on the left. Each unit costs gold (20 to spend). Drag a placed unit to reposition it, or back
   onto the panel to refund it. Press *Blue ready*, then Red does the same on the right.
2. **Battle** - Players alternate turns. Tap (or drag) one of your units:
   white hexes = where it can move, red ring = enemies it can attack. Each unit may move once and
   then attack once per turn. Press *End turn* when done.
3. **Win** by destroying the enemy castle.

### Units

| Unit     | Cost | HP | ATK | DEF | Move | Range | Notes                                  |
|----------|------|----|-----|-----|------|-------|----------------------------------------|
| Castle   | -    | 60 | 6   | 8   | 0    | 1-2   | Lose it and you lose                   |
| Footman  | 2    | 20 | 6   | 4   | 3    | 1     | x1.5 vs Spearman                       |
| Spearman | 3    | 22 | 5   | 5   | 3    | 1     | x2 vs Cavalry                          |
| Archer   | 3    | 14 | 5   | 2   | 3    | 2-3   | x1.25 vs Footman, can't hit adjacent   |
| Cavalry  | 4    | 24 | 8   | 3   | 5    | 1     | x1.5 vs Archer/Catapult, no mountains  |
| Catapult | 5    | 16 | 10  | 1   | 2    | 2-4   | x2 vs Castle, no mountains             |

**Energy**: moving costs 1 per movement point, attacking costs 3. Each turn a unit regains 3
(+3 more if it rested the previous turn). Tired units (< 1/3 energy) hit 25% softer; wounded units
also hit softer. Defenders strike back at 50% if the attacker is within their range.

### Terrain

| Terrain   | Move cost              | Defence | Other                         |
|-----------|------------------------|---------|-------------------------------|
| Grassland | 1                      | 0%      |                               |
| Forest    | 2 (3 cavalry/catapult) | +25%    |                               |
| Hills     | 2                      | +15%    | +1 range for ranged units     |
| Mountains | 3 (cavalry/catapult: no)| +40%   | +1 range for ranged units     |
| River     | impassable             |         | cross at bridges              |
| Bridge    | 1                      | -10%    |                               |

## Code map

```
app/src/main/java/com/castleprotection/game/
  MainActivity.java            XML palette -> drag sources, buttons, info/log panel
  hex/
    Hex.java                   hex coordinate: neighbours, distance (odd-r offset <-> axial)
    HexLayout.java             hex <-> pixel conversion, hexagon Path, fit-to-view
  model/                       pure game logic, no Views (unit-testable)
    GameState.java             phases, turns, gold, validation of every action, Listener
    Unit.java / UnitType.java  per-unit state / static stat table + type bonuses
    Terrain.java               move cost, defence, range bonus per terrain
    HexMap.java                terrain grid
    MapGenerator.java          random clusters + gap-free river + bridges
    Pathfinder.java            Dijkstra over hexes with terrain costs
    Combat.java                damage formula, ranges, counter-attacks
  ui/
    HexBoardView.java          renders the board, taps, drag & drop target, move animation
    UnitPainter.java           draws unit tokens + HP/energy bars
    UnitDragShadowBuilder.java the token image that follows the finger while dragging
    AnimatedBackgroundView.java  background image or animated GIF (XML attrs imageSrc / gifSrc)
app/src/main/res/
  layout/activity_main.xml     board + side panel + palette items (android:tag = UnitType)
  drawable/ic_unit_*.xml       vector icons for the units
  values/attrs.xml             custom attributes of AnimatedBackgroundView
```

Data flow: views never change units directly. They call `GameState` methods (`deploy`, `move`,
`attack`, `endTurn`...), which validate the action, update the model and call
`Listener.onStateChanged()`; `MainActivity` then refreshes the panel and the board.

## Integrating / extending

- **Embed the board elsewhere**: put `<com.castleprotection.game.ui.HexBoardView>` in any layout,
  create a `GameState`, call `newGame()` and `board.setGameState(state)`, and forward
  `GameState.Listener.onStateChanged()` to `board.refresh()`.
- **Make any XML view a drag source**: start a drag with
  `HexBoardView.startDragCompat(view, clipData, shadow, UnitType.X)`; the board accepts any drag
  whose local state is a `UnitType` (new unit) or a `Unit` (existing unit).
- **Add a unit**: add a row to `UnitType`, a vector icon in `res/drawable`, and a palette item
  in `activity_main.xml` with `android:tag="YOUR_TYPE"`.
- **Add a terrain**: add a row to `Terrain`, a decoration case in
  `HexBoardView.drawTerrainDecoration`, and place it in `MapGenerator`.
- **Background**: replace `res/drawable/bg_battlefield.xml` with `res/drawable-nodpi/bg_battlefield.png`
  (or `.jpg`) - no code change. For a GIF put it in `res/raw/` and add
  `app:gifSrc="@raw/name"` to the `AnimatedBackgroundView` in the layout.
- **Change board size / gold / zones**: constants at the top of `GameState`.
- **AI opponent**: implement a class that, on Red's turn, loops over Red's units and calls
  `reachableFor` / `move` / `attackTargets` / `attack`, then `endTurn()`.

## References

- Hex grids (coordinates, neighbours, distance, pixel conversion, rounding, ranges):
  https://www.redblobgames.com/grids/hexagons/
- Dijkstra / pathfinding on grids: https://www.redblobgames.com/pathfinding/a-star/introduction.html
- Android drag and drop: https://developer.android.com/guide/topics/ui/drag-drop
- Custom drawing on Canvas: https://developer.android.com/training/custom-views/custom-drawing
- Custom view XML attributes: https://developer.android.com/training/custom-views/create-view#customattr
- Vector drawables: https://developer.android.com/guide/topics/graphics/vector-drawable-resources
- GIF decoding with `Movie`: https://developer.android.com/reference/android/graphics/Movie
- Immersive full-screen: https://developer.android.com/training/system-ui/immersive
- AGP / Gradle compatibility: https://developer.android.com/studio/releases/gradle-plugin#updating-gradle
