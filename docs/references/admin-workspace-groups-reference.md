# Z-CAB Admin Workspace — All Duty Groups Reference

Reference image: `docs/references/admin-workspace-groups-reference.jpg` (attach the supplied screenshot at this path when committing image assets).

Use this screenshot as the visual target for recreating the Admin Workspace page in native Jetpack Compose.

## Layout and hierarchy

1. **Header**
   - Z-CAB vehicle mark, “ADMIN WORKSPACE” title, and “ALL Z-CAB DUTY GROUPS” subtitle.
   - Sync state/time indicator.
   - Today / Tomorrow segmented date controls and date picker.
   - CSV Export, Print, and Reset Demo Data actions.

2. **Summary metrics**
   - Total Groups, Assigned, Unassigned, and Over Capacity cards.
   - Each card displays a prominent count and a distinct, readable status icon.

3. **Schedule and assignment panel**
   - Selected schedule date.
   - Add Group, Add Driver, and Add Student actions.
   - Approved-driver selector, Unassign, Assign Driver, Group Students, and Refresh actions.
   - Helper text explaining the selection/assignment flow.

4. **Workspace section selectors**
   - All Z-CAB Groups.
   - Manage Students • Morning Pick-up.
   - Manage Students • Drop-off.
   - Duty Assignment Overview with alert count.

5. **Search and filters**
   - Select All and selected count.
   - Search groups, zone, or driver.
   - All / Assigned / Unassigned / Over Capacity filters.
   - Zone selector and Cards / Table view toggle.

6. **Duty group cards**
   - Responsive two-column grid on wide screens; one column on narrow phone widths.
   - Each card shows selection checkbox, group code/name, zone and operating time.
   - Assigned / Unassigned and Over Capacity status chips.
   - Driver selector and remove/unassign control; an Assign action for unassigned groups.
   - Peak utilization label, seats used/capacity, and progress bar.
   - Morning Pick-up and Drop-off student counts in separate colored information panels.
   - View Students, Edit, and Delete actions.

## Screenshot data (visual sample only)

The screenshot displays six example groups:
- A1 — North Zone — 07:05–07:45 AM — Ravi Kumar (4 seats) — 6/4 seats — 6 morning / 4 drop-off students — Assigned, Over Capacity (+2).
- B1 — Central Zone — 07:10–07:50 AM — Priya Nair (6 seats) — 4/6 seats — 4 morning / 4 drop-off students — Assigned.
- C1 — South Zone — 07:00–07:40 AM — Karthik Raj (7 seats) — 5/7 seats — 4 morning / 5 drop-off students — Assigned.
- D1 — East Zone — 07:15–07:55 AM — Meena Sundaram (6 seats) — 3/6 seats — 3 morning / 3 drop-off students — Assigned.
- E1 — West Zone — 07:10–07:45 AM — Unassigned — 3/6 seats — 2 morning / 3 drop-off students — Unassigned.
- F1 — Airport/Express Zone — 07:00–07:35 AM — Unassigned — 3/7 seats — 2 morning / 3 drop-off students — Unassigned.

These names and counts are reference/demo content only. Do not hardcode them into production; bind cards, counts, statuses, drivers, students, and schedule values to the existing Firestore-backed state.

## Implementation requirements

- Recreate the screenshot's visual hierarchy, spacing, rounded white/glass cards, light background, subtle borders/shadows, emerald assigned accents, red unassigned/over-capacity alerts, and clear typography.
- Preserve current Z-CAB app navigation and existing button positions/interaction intent wherever already implemented.
- Connect every action to its existing Admin callbacks and Firestore-backed data; no decorative/inert controls.
- Keep Admin's fleet-wide view separate from the Driver workspace's UID-filtered assigned-duty view.
- Preserve the single signed-in owner account's Admin permissions and Driver capability. Do not create a second account or downgrade the Admin role.
- Preserve Firebase Authentication, Firestore schema/rules, GPS tracking, student roster, attendance, and trip lifecycle. Do not introduce schema changes or permissive security rules for this visual recreation.
- Do not treat the screenshot's “Reset Demo Data” action as permission to reset production data; retain existing safe demo-only protections.
- Do not merge this PR. Keep it Draft pending successful build and owner device testing on Infinix GT 30 Pro / Android 16.


## Implementation progress

- Native Admin duty-management cards now render one card per duty key (six separate shift cards) rather than combining morning and afternoon shifts into three institution cards.
- On screens at least 600 dp wide, cards render in a two-column grid; on narrower phones they remain a single vertical column.
- The Driver workspace duty list now explicitly queries `driverUid == current Firebase UID` and rechecks the UID on every returned document.
- The Admin fleet view remains a separate all-groups query.
- Driver screen headings now state that they show only the signed-in account's assigned groups.

The screenshot's richer date/filter/summary toolbar and exact visual details still require further implementation and device review. The supplied screenshot binary is not yet stored in this repository; this Markdown file records its requirements.
