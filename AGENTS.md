# Ifasi 3 contributor instructions

## Prototype Android UI changes first

- Before changing the app UI, render the proposed design with Android Studio’s in-memory Compose preview tool (`studio_show_in_memory_compose_preview`). This includes small changes to fields, spacing, colors, sheets and menus. Use a context file in the app module, the real theme and existing components with fictional data.
- Keep exploration in memory. Show the rendered options with short labels and explain the tradeoff. For forms, show empty and filled states at the same phone width. Include long or multiline content when relevant.
- Wait for the user to choose or approve the design before editing the app UI. If they have already approved a prototype and ask to implement it, proceed with that design. If rendering fails, report the issue and keep the app UI unchanged until the user agrees on a path forward.
- After implementation, compare the running screen with the chosen preview. Verify the keyboard, large text, light and dark themes, and reachability of the primary action on a small phone.

## Compact Material 3 design

- Follow [IfasiTheme.kt](app/src/main/java/rw/ifasi3/IfasiTheme.kt) and its `Compact` values. Use the current teal and mint palette. For older screenshots or conflicting palette guidance in [compact-design.md](docs/compact-design.md), defer to the current theme and the approved design.
- Match the density of `CompactSearchField`. Aim for a 40 dp visible single-line control within a minimum 48 dp touch target, 18–20 dp leading icons, 14 sp body text and 8 dp between related controls. Use 12 dp gutters and card corners, and 20 dp top corners on sheets. Avoid stacking default field padding and extra spacers.
- Keep optional inputs compact when empty. Let multiline details grow with content. Preserve labels, focus feedback, keyboard types, validation, accessible touch targets and scrolling when space is tight. Allow text to scale without clipping.

## Publisher changes and verification

- Keep the shared add/edit form consistent across Publishers and the assignment picker. Only the full name is required. Clear optional fields when adding another person. Preserve existing records, assignments and walking starts during Room upgrades.
- Keep Import and Export in the Publishers header menu and Appearance on Territories. Publisher CSV exports always include the Name, Phone number and Other details headers. Keep the two switches independent and on by default. Leave missing or disabled values blank, match the preview to the file and preserve multiline notes. Skip existing, archived and repeated names on import and recheck names in the save transaction.
- Use Android Studio tools for project work. Run relevant unit and device tests after implementation. Use isolated test data and preserve the demo emulator’s saved records. See [How Ifasi 3 works](docs/how-it-works.md) for current workflows.
