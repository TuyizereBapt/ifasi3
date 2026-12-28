# Compact design for Ifasi 3

[Try the standalone prototype](ifasi-compact.html) · [Current Android behavior](how-it-works.md) · [Original prototype](ifasi-prototype.html)

The compact design is implemented in Jetpack Compose. See the [installed phone map](compact-phone.png) and [verification notes](reviews/2026-12-23/compact-compose/README.md). The standalone HTML file is a separate demonstration that opens directly in a browser. It works offline with the bundled Kigali map. The sample publisher names, assignment dates and returns are fictional. Reloading restores the samples. The app database stays untouched.

## Try the browser demo on a phone

1. Start on **All**. Drag and pinch across a zone boundary. Sections and street names should become readable without opening a territory. Use the expand icon to hide the surrounding controls.
2. Hold **Bibare 1** and choose **Zoom to zone**. Hold the lower edge of **3**. Choose **Keep exploring** and check that the same place stays under your finger.
3. Search for **106**, open **Details** and try a handover. In **Dashboard**, compare the due list and the Kanombe 2 total. Open **Reports** to check both history entries. The download contains only demo data.
4. In **Publishers**, try a long name and the available-only filter. Use the overflow menu to compare light, dark and system appearance. On a wider screen use the appearance icon in the left rail.

Location uses a simulated marker. **Navigate** previews the saved coordinates. No location permission or external routing is needed. The nearest road is a reference point, and the demo cannot establish pedestrian access.

## Layout decisions

Keep Material 3, the indigo identity and the four destinations. Reduce empty space around the map and rows. Preserve readable street names, distinct territory numbers and a clear hierarchy between the selected section and its neighbors.

| Element | Phone layout | Interaction |
| --- | --- | --- |
| Map | Floating 52 dp search surface with a zone row underneath | Drag to pan, pinch to zoom, hold a territory for details or a zone label to zoom. A tap places a pin only during Set start. |
| Summary | Status strip peek sheet with territory count and segmented status bar | Tap or swipe up on the sheet to open the territory list scoped to the current zone. Use full map to hide controls. |
| Navigation | Four labeled destinations in 64 dp | Keep labels visible by default. Full map has a dedicated restore button. |
| Publishers | 56 dp rows, 34 dp initials and a compact status | Search by name, filter available people, open history or edit. |
| Dashboard | One utilization summary and a two-column count grid | Select a count to inspect that status. List imminent deadlines first. |
| Reports | One row of periods and a download action | Filter by assignment start date. Open the territory from any record. |

The HTML demo uses a left rail and persistent map panel from 800 CSS pixels. Android chooses by available window size. Below 600 dp it uses four labeled tabs. At 600 dp it switches to a navigation rail. From 800 dp wide and 360 dp high it also shows a 312 dp panel with zones, numbered sections or history. Full map hides the surrounding controls. The three-dot menu on each Android screen opens the same appearance settings.

## Compose tokens

| Token | Value | Use |
| --- | --- | --- |
| Spacing | 4, 8, 12, 16, 24 dp | 12 dp outer margin on compact screens, 8 dp between related actions |
| Shape | 10–12 dp corners, 20 dp sheet corners | Rows share a surface and dividers. Chips and status labels are fully rounded. |
| Type | 18 sp title, 16 sp section, 14 sp body, 12 sp supporting, 11 sp navigation | Treat as scalable text. Wrap or expand a row before obscuring an action. |
| Touch | 48 dp target, 32 dp chip face, 40 dp map control | Keep touch targets separate even when the visible control is smaller. |
| Light | Ink `#1B2035`, indigo `#5740D7`, canvas `#EDF0F2` | Use filled indigo for the primary action. |
| Dark | Ink `#F0F1FA`, indigo `#B7AAFF`, canvas `#21293B` | Keep roads lighter than land and outlines distinct. |

Use zone colors for geography. Pair assignment colors with text in lists and details. Available is green, Assigned is indigo, Due soon is amber, and Overdue is red. Preserve Browse and search as alternatives to holding a small map feature. On desktop the arrow keys pan, plus and minus zoom, and Enter inspects the center.

## Android implementation

[IfasiTheme.kt](../app/src/main/java/rw/ifasi3/IfasiTheme.kt) defines the palette, typography, compact sizes and appearance preference. [MapControls.kt](../app/src/main/java/rw/ifasi3/MapControls.kt) contains the header, chips, map controls and side panel. [RecordsScreens.kt](../app/src/main/java/rw/ifasi3/RecordsScreens.kt) applies the same spacing and status colors to publishers, the dashboard and reports.

The Android app uses the existing local records, real foreground location and saved walking starts. **Navigate** sends the saved coordinates to an external walking directions service. Confirm the entrance on location before using it for fieldwork. The [Android guide](how-it-works.md) explains what is stored.
