# How Ifasi 3 works

**Android 0.1.0** · [Phone view](compact-phone.png) · [Compact design](compact-design.md) · [Project setup](../README.md)

Ifasi 3 helps you find a territory in Kigali, assign it to one or more publishers and track when it comes back. The map contains **7 zones and 146 numbered territories**. A zone groups nearby territories. Each numbered section from the QGIS assignments layer can be assigned separately.

The first time you open the app, all 146 territories are available. You can explore the map before adding any publishers.

<img src="compact-phone.png" alt="Ifasi 3 phone map showing seven Kigali zones, the territory count and Browse" width="300">

## Make room for the map

- Tap or swipe up on the bottom territory summary bar to expand the territory list for the current zone.
- Tap **Full map** above the location button to hide the header, chips, summary and tabs. Use **Restore controls** or Android Back to return to that view. **Fit map** changes the framing instead.
- Open the three-dot menu on **Territories** and choose **System**, **Light** or **Dark**. The choice persists on this device.
- Wider windows put navigation on the left. When there is room, a side panel shows the zone list, numbered sections or territory history alongside the map. A mouse wheel zooms the map. With the map focused, the arrow keys pan, + and − zoom, and Enter opens details at the center.

## Change map layers

Tap the stacked **Map layers** icon above **Full map**. The same control is available in full-map mode.

- **Offline** uses the bundled Kigali streets and works without a connection. This is the starting layer.
- **Google roads** adds Google's street names, points of interest and nearby businesses.
- **Satellite** uses Google hybrid imagery, including road and place labels.

Switching layers keeps the current view and selection. The colored outlines, numbered badges, long-press gesture, position and saved walking start belong to Ifasi. Pan and zoom freely. A quick tap places a pin only while choosing a walking start. Check the actual entrance before walking.

Google layers require an internet connection and a configured build. If the initial map cannot load, the offline map remains available. Choose **Offline** manually if coverage drops during use. Under **Open this view in Google Maps**, choose **Roads** or **Satellite** to send only the current map center, zoom and map type to the external app or browser. It will not show Ifasi’s private overlays.

## Find a territory

Open **Territories** and leave **All** selected to explore the whole map. Drag with one finger and pinch to zoom in or out. As you zoom in, individual sections and street names appear. A quick tap on the map leaves the view unchanged. North stays at the top.

**Touch and hold a numbered badge or a point inside a territory** to open its full details. This works even on **All**, before numbers appear. A badge always opens the territory it names, even when a short line connects it to a different spot.

- Hold a zone name on the overview to zoom straight to its numbered sections.
- Swipe the sheet down or press Back to keep exploring at the same position and zoom.
- Tap the focus icon beside the status to zoom to the territory. **Set on map** opens the selected boundary for choosing a walking start.
- The chips at the top and the bottom territory list sheet are one-tap shortcuts. Tap **All** to return to the full map or **Fit map** to reframe the current selection.

**Try territory 106.** Tap the bottom summary bar, type **106** and select **Territory 106**. The map opens in **Kanombe 2**. The boundary curves around territory 105, so check the outline before choosing where to walk.

The **search icon** looks across all seven zones, even when a territory is open. Tapping the bottom summary bar starts in the zone you’re viewing. Search by number, zone or current publisher. Tap **Search all zones** to widen the search without retyping it. **All statuses** clears just the status filter.

## Choose a walking start and get directions

1. Select a territory and tap **Set start**.
2. Zoom in and tap a public access point you know inside the highlighted boundary. Check the pin against the road and the boundary. **Save start** becomes available when the pin is inside the territory.
3. Tap **Save start**, then **Navigate**. Ifasi sends the saved coordinates to Google Maps for walking directions. Maps may open in a browser and may need internet access.
4. To correct a pin, open **Details** and choose **Move start** or **Clear start**. **Navigate** waits for the latest save. Clearing the pin brings back **Set start**. Each territory keeps its own pin when the publisher changes.

The number marks the territory on the map. **Details → Road reference** shows the closest named road within 500 m of the territory marker and its straight-line distance from that point. The road may be outside the boundary. A nearby road does not establish public access. If you do not know an entrance, leave the start unset until you can confirm one.

### Check your position

Tap the location button above **Fit map** and allow location access. The blue dot shows your position and the circle shows the reported accuracy. Tap the button again to turn location off. Ifasi only requests updates while the map is in use and does not save your position.

| Map message | Meaning |
| --- | --- |
| Inside territory | Your reported position is inside the selected section and the accuracy circle falls within its boundary. |
| Boundary uncertain | The accuracy circle reaches the boundary. Check the street and wait for a more precise reading. |
| Outside mapped area | Your reported position is outside the mapped territories. Ifasi hides distance estimates until you return to the mapped area. |
| Distance to the boundary or start | The distance is a straight line. A walking route may be longer. |

## Assign a territory

1. Open **Publishers**, tap **Add publisher**, enter a name and optionally fill in **Phone number** and **Other details**, then tap **Save publisher**. Select **Add another after saving** to keep entering publishers. You can also add someone while making an assignment.
2. Hold a territory and choose **Assign territory**. You can also tap **Details** on an already selected territory.
3. Check one or more names. You can search for the next person without losing your selection. Tap a name’s × to remove it before confirming. Each publisher can hold one open territory at a time.
4. Check **Due back** and tap **Confirm**. Everyone on the assignment shares the same start date (today) and due date (four months from today by default). You can change it to today or any later date.

In **Publishers**, search by name or tap **Available** to see people without an open assignment. Tap a name or choose **View assignments** from its menu. The list shows up to 50 characters of **Other details** beside the name, shortened further to fit the screen. Open the publisher to see their phone number and full notes above the assignment. Use the pencil to edit their name, phone or details. Clear an optional field and save to remove it.

- With an active assignment, check the dates and who shares the territory. Tap **View territory** to open the map. Choose **Release** or **Release for all** to review and confirm a return.
- With no current assignment, tap **Assign territory** and choose an available territory by number or zone. The publisher is already selected. You can add others, set the due date and confirm.
- **Past assignments** appears after the first return. It shows returned territories newest first. Tap **All time** to filter by when assignments started in the last **6 months** or **1 year**. The current assignment stays visible. Tap a past entry to see that territory on the map.

Back from the map returns to the publisher list with your search intact. Opening a territory from **Dashboard** or **Reports** also returns you to that tab when you go back.

### Delete one assignment

In **Publishers**, tap the publisher and find the entry by territory number and dates. Open the three-dot menu beside that entry and choose **Delete assignment**. Review all names, territory, dates and warning, then choose **Delete assignment** or **Cancel**.

Deletion permanently removes just that record from history and future CSV exports. Deleting a shared assignment removes it from every listed publisher’s history. Deleting a current assignment frees the territory and all its publishers. Deleting an earlier record leaves any subsequent holder unchanged. Walking starts and previously exported files stay intact. If the assignment has changed since you opened the prompt, reopen its history before trying again.

Use **Release** for an ordinary return so the dates remain in reports.

### Import and export publishers

Open the three-dot menu in the **Publishers** header. The menu beside a name applies to that person only.

- **Export to CSV** saves all active publishers, including people outside the current search. Both switches start on. Turning off **Include phone numbers** or **Include other details** leaves that column blank. Check the preview, then tap **Save CSV file**. The file includes full notes when enabled and excludes assignments and archived publishers.
- **Import from CSV** reads UTF-8 files with a header row. Only the name is required. Leave missing phone numbers and notes blank. If you edit the CSV in a spreadsheet, set the phone column to text to keep leading zeroes. Names can have up to 100 characters and phone numbers up to 40. The limits are 2 MB per file and 10,000 new publishers per import.
- Review the new names, phone numbers and notes. Existing names, including archived publishers, are skipped even if their phone numbers or notes differ. If a name appears more than once, the first valid row wins. Matching ignores case and extra spaces. The app checks again when saving and never replaces a publisher or an assignment.

```csv
Name,Phone number,Other details
Aline Keza,0780000001,"Mornings, except Mondays"
Bosco Keza,,Saturdays
Daniel Mugabo,,
```

### Remove a publisher

Open the three-dot menu on the publisher’s row. **Delete publisher** asks for confirmation and permanently removes someone without assignments. For a person with an open territory, first release or reassign it. If they have previous assignments, use **Archive publisher**. This removes them from the active list and assignment picker while preserving their history and report entries.

Use the archive icon at the top of Publishers to find archived people. Open a name and choose **Restore publisher**, then use the people icon to return to the active list.

### Record a return or handover

Hold the territory to open its details. Choose **Release** to record a return for everyone on the assignment, even when you open it from one person’s history. To change who holds a territory, choose **Reassign** and select everyone who will hold it next, including any current holders who are staying. Confirming a handover closes the previous assignment and starts the new one. Both remain in **History**.

## See what needs attention

**Dashboard** shows how many territories are in use, available publishers and totals by zone. Tap a status count or a zone to browse the matching territories. Tap a row under **Needs attention** to open a territory due soon or overdue.

| Status | When it applies |
| --- | --- |
| Available | There is no open assignment. |
| Assigned | The due date is more than seven days away. |
| Due soon | The due date is today or within the next seven days. |
| Overdue | The due date has passed. The assignment stays open until release or reassignment. |

## Export a report

Open **Reports** and select **4 mo**, **6 mo** or **12 mo**. The period uses the date each assignment **started**. Use the sort control to order records and CSV exports by **Territory number**, **Newest first** or **Oldest first**.

Tap the download icon and choose where to save the CSV. Each assignment gets one row with its zone, territory, all publisher names in the Publisher column, assignment date, due date and return date. A blank return date means the assignment is open. Export is available when the selected period contains records.

## Data and current limits

- The map, road labels, publisher list, assignments and reports work offline. Map boundaries come from a bundled QGIS export. Editing the QGIS project does not automatically update the app. The PDF landmark annotations are omitted.
- Records and walking starts belong to this installation. There is no device sync, backup restore or automatic import from Ifasi 2. Territory numbers changed between editions. Check boundaries before transferring any old records.
- A publisher CSV can add missing contacts. It cannot restore assignment history or walking starts. Keep exported names, phone numbers and notes private.

## Compact design and demo

[Try the compact prototype](ifasi-compact.html) or [read the design document](compact-design.md). The prototype runs offline with all 146 territories and fictional records. It demonstrates a collapsible summary, full-map view, compact lists and light or dark appearance. It simulates location and directions. Reload the page to reset the sample records.

See the [journey definitions](../app/src/journeysTest/README.md) and [compact Android review](reviews/2026-12-23/compact-compose/README.md) for checks on the installed app.

## Original HTML prototype

[Open the interactive prototype](ifasi-prototype.html) in a browser to explore the original design. It uses an earlier Bibare map and sample records. Changes stay in the browser and do not affect the Android app. Use the Android map for fieldwork.

The prototype demonstrates territory editing and archiving, custom report dates and JSON backup and restore. Those features are outside the current Android release. The Android app uses the saved walking start for directions, while the prototype uses a sample reference point.
