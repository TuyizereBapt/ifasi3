# Ifasi 3 Android Journeys

Open a `.journey.xml` file in Android Studio and ask the Android Journeys agent to run it against the connected emulator. The app must already be showing the screen in the description. Each numbered result in a report corresponds to one action in that file. A journey stops at the first failed expectation.

These journeys cover the [compact Compose app](../../../docs/compact-design.md). The HTML demo uses separate sample data.

See the [publisher and map checks](../../../docs/reviews/2026-12-23/publishers-and-layers/README.md), [compact app results](../../../docs/reviews/2026-12-23/compact-compose/README.md) and the [earlier baseline](../../../docs/reviews/2026-12-23/compact-baseline/README.md).

## Read-only checks

Start each run on the fitted **All** overview in portrait. Return to it between journeys by closing any sheet, choosing Territories, going back from any selection and tapping All. Normal map taps leave the current view untouched. Only a hold opens a preview.

| Journey | Coverage |
| --- | --- |
| [Google road and satellite layers](map_layers.journey.xml) | Check live labels, imagery and territory boundaries, then return to the offline map. Requires Google Play services, an authorized key and internet. |
| [Map exploration](map_exploration.journey.xml) | Distinguish badges 3 and 17, compare a quick tap and a hold, close the sheet and return to All. |
| [Main tabs](main_tabs.journey.xml) | Open all four destinations and return to the map. |
| [Compact map controls](compact_controls.journey.xml) | Collapse the summary, use Full map and restore the same zone with Android Back and the restore icon. |
| [Zone and fit](zone_fit.journey.xml) | Hold a zone name to zoom, pan and restore framing. |
| [Cross-zone search](cross_zone.journey.xml) | Search from 106 to 26, then expand a zone search without losing its text. |
| [Location prompt](location_prompt.journey.xml) | Cancel the explanation before Android asks for permission. Start without a location grant. |

## Isolated test data

Use a disposable installation for these flows. Keep personal publisher records out of test screenshots and exports. The publisher and assignment tests each assume a fresh sample database. The report test reuses the two returned assignments from the assignment cycle.

| Journey | Coverage |
| --- | --- |
| [Delete one assignment](delete_assignment.journey.xml) | Cancel and confirm corrections for old and current assignments while protecting the newer holder and the walking start. |
| [Publisher actions](publisher_actions.journey.xml) | Scroll a large synthetic list, view history, release, archive, restore and confirm or cancel deletion. |
| [Walking start](walking_start.journey.xml) | Reject a pin in 105, save a pin in 106, move it and clear it. |
| [Publisher editing](publisher_edit.journey.xml) | Blank input, create, search, rename, returning to search and singular counts. |
| [Assignment cycle](assignment_cycle.journey.xml) | Inline creation, due date, dashboard and publisher links, selecting two people, removing a name, handover, cancellation, release and history. |
| [Report periods](report_periods.journey.xml) | Open a returned assignment, return to Reports, compare periods and cancel the CSV picker. |

## Keeping tests reproducible

When testing a new interaction, save its starting conditions and expectations here. Keep coordinates, device-specific commands, screenshots and dated outcomes in a separate report. Use synthetic records for any write test. Update a journey when its intended behavior changes and keep historical reports intact.

The [original walkthrough](../../../docs/reviews/2026-12-23/report.md) predates long-press selection. The XML flows use the current gestures. [Compose tests](../androidTest/java/rw/ifasi3/LiveScreensTest.kt) cover multi-touch timing, repeated pin writes and interception of the outgoing walking request in an isolated database. [Local tests](../test/java/rw/ifasi3/AtlasTest.kt) check geometry, number hit areas, GPS limits and deadlines.
