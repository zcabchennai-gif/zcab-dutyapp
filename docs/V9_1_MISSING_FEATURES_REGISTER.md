# Z-CAB V9.1 — Missing Features Implementation Register

This register translates the V9.1 dashboard reference and owner-approved PR #28 scope into implementation and verification work. It is a work plan, not a claim that the listed features are already implemented.

## Non-negotiable compatibility
- Keep package/application ID `com.zcab.app`, existing Firebase project and existing user, trip, duty-group, attendance and GPS records.
- Preserve trip status strings exactly: `Assigned`, `Pickup started`, `Child onboard`, `Reached destination`, `Completed`.
- Keep all schedules interpreted in `Asia/Kolkata`.
- Additive Firestore/Storage schema changes only. No permissive rules and no production sample/demo records.
- PR #28 remains Draft until the owner confirms installation and testing on Infinix GT 30 Pro / Android 16.

## Phase 1 — Reliability and duty execution (blocker)
- [ ] Admin assignment: approved, enabled drivers only; atomic/consistent assignment state; visible success/failure and safe retry.
- [ ] Real-time roster: assigned driver sees only their enabled groups; parent sees only linked children; stale listeners are removed on workspace changes.
- [ ] Duty lifecycle: idempotent start/stop and completion; duplicate taps/events do not duplicate trips or history; stop individual and group GPS when a duty ends or driver is unassigned.
- [ ] GPS: authorized active-duty gate, permission handling, connectivity recovery, freshness timestamp, stale/offline state and listener/service cleanup.
- [ ] Calls and WhatsApp: validate phone numbers, normalize international dialing, launch explicit intents and show useful errors if the target app is unavailable.
- [ ] Navigation: distinct pickup/home/school destinations; validate coordinates/URLs and handle missing map applications.
- [ ] Reminders: exact 12/24-hour parsing, Asia/Kolkata timezone, Android 13+ notification permission and Android 16 scheduling verification.
- [ ] Trip lifecycle tests preserve the five exact production status values.

## Phase 2 — Business and money management
- [ ] Monthly student billing with Admin-configurable fee amount, billing month, institution/group and student association.
- [ ] Payment ledger: amount due, amount received, balance, date, method/reference and payment history.
- [ ] Driver earnings and monthly business summaries, with clear separation between gross collections and driver payout.
- [ ] Payment reminders with opt-out/overdue handling and audit history.
- [ ] No payment gateway or collection integration until separately specified, secured and approved. Never store card, UPI PIN or banking credentials.

## Phase 3 — Complete role dashboards
- [ ] Admin: approval centre, group/shift management, assigned driver, trip monitor, attendance, duty history, billing, payments, reports, backup status and app settings.
- [ ] Driver: assigned-only roster, ordered stops, student contact, pickup/drop navigation, attendance/checkpoints, next-duty reminders, earnings summary and live GPS state.
- [ ] Parent/student: linked-child-only view, driver/duty details, journey stage, fresh/stale vehicle location, notices, booking and fee/payment status.
- [ ] Keep separate settings for Anjuman, SIET and AHI Academy morning/afternoon shifts.

## Phase 4 — Backup, documents and permissions
- [ ] JSON backup/restore with canonical payload SHA-256, checksum verification before writes, timestamp conflict protection and collection allowlist.
- [ ] Clearly show last successful backup and failure reason. Do not describe this as Blaze managed backup.
- [ ] Upload document bytes to Firebase Storage; keep metadata and storage paths in Firestore; enforce role/ownership rules.
- [ ] Permission centre for location, notifications, phone, contacts, microphone and physical activity; explain optional permissions and request them only at point of use.

## Phase 5 — Branding and interaction polish
- [ ] Use the owner's original glossy crowned-Z master artwork for adaptive foreground/background, legacy, round and monochrome launcher assets.
- [ ] Keep white / emerald-green / black palette, readable bold text, consistent cards and columns, clear ON-green / OFF-red switches.
- [ ] Working back navigation on every screen, large touch targets, haptic feedback, visible loading/empty/error/success states and smooth transitions.

## Required tests and release evidence
- [ ] Unit tests: billing arithmetic, payment balance, duplicate duty execution, role/ownership decisions, trip transition rules, roster filtering, GPS freshness and backup/restore.
- [ ] Rules tests: missing user, pending role, disabled account, unauthorized driver, unrelated parent and cross-family access are denied.
- [ ] Android CI: unit tests, debug APK build, package/signature verification and artifact upload.
- [ ] Manual device acceptance on Infinix GT 30 Pro / Android 16 for Admin, Driver and Parent flows, calls/WhatsApp, navigation, GPS, reminders, permissions, backup, billing and launcher icon.
- [ ] Keep this PR Draft; do not mark ready or merge before explicit owner confirmation.

## Delivery rule
Implement one phase at a time. A successful build proves compilation and packaging only; each feature remains incomplete until its relevant automated checks and real-device acceptance are recorded.
