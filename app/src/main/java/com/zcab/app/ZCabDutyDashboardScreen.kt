package com.zcab.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZCabCanvasTop = Color(0xFFFFFEFA)
private val ZCabCanvasBottom = Color(0xFFF0F2F4)
private val ZCabGold = Color(0xFFD4AF37)
private val ZCabGoldBright = Color(0xFFEAB308)
private val ZCabGreen = Color(0xFF16A34A)
private val ZCabGreenBright = Color(0xFF22C55E)
private val ZCabInk = Color(0xFF101216)
private val ZCabText = Color(0xFF17202B)
private val ZCabMuted = Color(0xFF3F4B59)
private val ZCabGlassWhite = Color(0xFFFFFFFF)
private val ZCabGlassBlack = Color(0xFF101216).copy(alpha = 0.92f)
private val ZCabGlassBorder = Color.White.copy(alpha = 0.9f)

data class ZCabUserItem(
    val uid: String,
    val name: String,
    val email: String,
    val role: String,
    val requestedRole: String = ""
)

data class ZCabTripItem(
    val id: String,
    val child: String,
    val route: String,
    val pickup: String,
    val driver: String,
    val status: String,
    val update: String
)

data class ZCabDutyGroupItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val enabled: Boolean,
    val pickupTimingEnabled: Boolean = true,
    val dropTimingEnabled: Boolean = true
)

@Composable
fun ZCabDutyDashboardScreen(
    userName: String,
    driverId: String,
    userRole: String,
    isAdmin: Boolean,
    isDutyOn: Boolean,
    planLabel: String,
    users: List<ZCabUserItem>,
    trips: List<ZCabTripItem>,
    assignedDutyGroups: List<ZCabDutyGroupItem>,
    onToggleDuty: (Boolean) -> Unit,
    onOpenMap: () -> Unit,
    onOpenMyTrips: () -> Unit,
    onOpenDutySchedules: () -> Unit,
    onOpenAssignedDutyGroups: () -> Unit,
    onOpenBooking: () -> Unit,
    onOpenBookingApprovals: () -> Unit,
    onOpenUserApprovals: () -> Unit,
    onManageDutyGroups: () -> Unit,
    onAllTrips: () -> Unit,
    onCallFamily: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    var adminExpanded by remember { mutableStateOf(true) }
    var tripsExpanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf("Assigned Groups") }
    var expandedGroups by remember { mutableStateOf(setOf<String>()) }
    var refreshIntervalSeconds by remember { mutableIntStateOf(30) }
    val scroll = rememberScrollState()
    val hapticFeedback = LocalHapticFeedback.current
    val pending = users.count { it.role.equals("pending", true) }
    val isParent = userRole.equals("parent", true) || userRole.equals("student", true)
    val groupCount = assignedDutyGroups.size

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(ZCabCanvasTop, ZCabCanvasBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Smoked-glass brand chrome with the gold Z-CAB identity.
        Surface(
            color = ZCabGlassBlack,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, ZCabGold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(22.dp))
        ) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("⌁  Z-CAB", color = ZCabGoldBright, fontSize = (27 * 1.25f).sp, fontWeight = FontWeight.Black)
                        Text("DUTY MANAGEMENT", color = Color.White.copy(alpha = .88f), fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Bold, letterSpacing = (2 * 1.25f).sp)
                    }
                    Surface(color = Color.White.copy(alpha = .10f), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, Color.White.copy(alpha = .16f))) {
                        Text("ONE DASHBOARD • DRIVER + ADMIN", color = Color.White, fontSize = (8 * 1.25f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = ZCabGold.copy(alpha = .18f), shape = CircleShape, border = BorderStroke(1.dp, ZCabGold)) {
                        Text("🚖", fontSize = (22 * 1.25f).sp, modifier = Modifier.padding(9.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(userName.ifBlank { "Z-CAB User" }, color = Color.White, fontSize = (15 * 1.25f).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!isParent) Text("Driver ID: $driverId", color = Color.White.copy(alpha = .68f), fontSize = (10 * 1.25f).sp)
                        Text(userRole.uppercase(), color = ZCabGoldBright, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Bold)
                    }
                    if (!isParent) {
                        Surface(
                            color = if (isDutyOn) ZCabGreen.copy(alpha = .22f) else Color.White.copy(alpha = .10f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, if (isDutyOn) ZCabGreenBright else Color.White.copy(alpha = .25f))
                        ) {
                            Row(Modifier.padding(horizontal = 9.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = isDutyOn,
                                    onCheckedChange = { next -> hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onToggleDuty(next) },
                                    modifier = Modifier.height(44.dp).width(64.dp),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = ZCabGreen,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color.Gray
                                    )
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isDutyOn) "DUTY ON" else "DUTY OFF", color = if (isDutyOn) ZCabGreenBright else Color.White, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = ZCabGreen.copy(alpha = .2f), shape = CircleShape) { Box(Modifier.size(7.dp).background(ZCabGreenBright, CircleShape)) }
                    Text("Z-CAB FLEET STATUS • CONNECTED", color = Color.White.copy(alpha = .78f), fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(planLabel, color = ZCabGold, fontSize = (8 * 1.25f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); adminExpanded = !adminExpanded },
                        border = BorderStroke(1.dp, ZCabGold.copy(alpha = .8f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ZCabGoldBright, containerColor = Color.White.copy(alpha = .06f)),
                        modifier = Modifier.align(Alignment.End).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) { Text(if (adminExpanded) "HIDE ADMIN  ▴" else "SHOW ADMIN  ▾", fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }

        if (isAdmin) {
            AnimatedVisibility(visible = adminExpanded) {
                GlassCard(dark = false) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ADMIN WORKSPACE", color = ZCabGold, fontSize = (13 * 1.25f).sp, fontWeight = FontWeight.Black)
                        Text("Review registrations, transport bookings and duty groups from one control centre.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                        DarkGlassAction("USER APPROVALS • PENDING ($pending)", onOpenUserApprovals)
                        DarkGlassAction("BOOKING APPROVALS • SCHOOL / COLLEGE / OFFICE", onOpenBookingApprovals)
                        DarkGlassAction("DUTY GROUP MANAGEMENT • SCHEDULES & STUDENTS", onManageDutyGroups)
                        DarkGlassAction("ASSIGN / REVIEW ALL 7 DUTY GROUPS", onManageDutyGroups)
                        DarkGlassAction(if (tripsExpanded) "HIDE ALL TRIPS ▲" else "SHOW ALL TRIPS ▼", { tripsExpanded = !tripsExpanded })
                        if (tripsExpanded) {
                            Text("FLEET TRIPS • ${trips.size}", color = ZCabGold, fontSize = (10 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
                            if (trips.isEmpty()) Text("No cloud trips found yet.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                            trips.forEach { trip -> TripSummary(trip) }
                            TextButton(onClick = { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onAllTrips() }) { Text("OPEN FULL TRIP MONITOR  →", color = ZCabGreen, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        if (isParent) {
            GlassCard {
                Text("PARENT & STUDENT WORKSPACE", color = ZCabGold, fontSize = (13 * 1.25f).sp, fontWeight = FontWeight.Black)
                Text(userName, color = ZCabText, fontSize = (18 * 1.25f).sp, fontWeight = FontWeight.Bold)
                DarkGlassAction("BOOK SCHOOL • COLLEGE • OFFICE TRANSPORT", onOpenBooking)
                DarkGlassAction("MY CHILD'S JOURNEYS", onOpenMyTrips)
            }
        } else {
            // Compact dashboard metrics; unavailable data is shown honestly, not guessed.
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MetricTile("TODAY DUTY", "$groupCount", "Assigned groups", Modifier.weight(1f))
                MetricTile("STUDENTS", "—", "Open group list", Modifier.weight(1f))
                MetricTile("NEXT PICKUP", "—", "Schedule details", Modifier.weight(1f), goldValue = true)
                Surface(
                    color = ZCabGlassBlack, shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ZCabGold.copy(alpha = .55f)),
                    modifier = Modifier.weight(1f).height(104.dp)
                ) {
                    Column(Modifier.fillMaxSize().padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Surface(onClick = { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onRefresh() }, color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                                Text("↻", color = ZCabGoldBright, fontSize = (25 * 1.25f).sp, fontWeight = FontWeight.Black)
                                Text("REFRESH NOW", color = Color.White, fontSize = (8 * 1.25f).sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AUTO-REFRESH", color = ZCabText, fontSize = (11 * 1.25f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Interval: ${refreshIntervalSeconds}s", color = ZCabMuted, fontSize = (10 * 1.25f).sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(15, 30, 60, 120, 300).forEach { seconds ->
                        FilterChip(
                            selected = refreshIntervalSeconds == seconds,
                            onClick = { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); refreshIntervalSeconds = seconds },
                            label = { Text("${seconds}s", fontSize = (8 * 1.25f).sp) }
                        )
                    }
                }
                Text("The interval is a saved screen preference only. Data refreshes when you tap REFRESH NOW.", color = ZCabMuted, fontSize = (9 * 1.25f).sp)
            }

            GlassCard {
                Text("QUICK ACTIONS", color = ZCabGold, fontSize = (11 * 1.25f).sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction("⌖", "GO TO / MAP", onOpenMap, Modifier.weight(1f))
                    QuickAction("◷", "MY TRIPS", onOpenMyTrips, Modifier.weight(1f))
                }
                QuickAction("☷", "MY DUTY SCHEDULES • PICKUP & DROP", onOpenDutySchedules, Modifier.fillMaxWidth())
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Assigned Groups", "Today Schedule", "Live Trip", "History").forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            activeTab = tab
                            when (tab) {
                                "Today Schedule" -> onOpenDutySchedules()
                                "Live Trip" -> onOpenMyTrips()
                                "History" -> onOpenMyTrips()
                            }
                        },
                        color = if (selected) ZCabGlassBlack else Color.White.copy(alpha = .72f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (selected) ZCabGold else Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            when (tab) { "Assigned Groups" -> "GROUPS"; "Today Schedule" -> "TODAY"; "Live Trip" -> "LIVE"; else -> "HISTORY" },
                            color = if (selected) ZCabGoldBright else ZCabText,
                            fontSize = (8 * 1.25f).sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(vertical = 11.dp).wrapContentWidth(Alignment.CenterHorizontally)
                        )
                    }
                }
            }

            when (activeTab) {
                "Assigned Groups" -> {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("MY ASSIGNED DUTY GROUPS", color = ZCabGold, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.Black)
                                Text("Each duty keeps its own group and timing controls.", color = ZCabMuted, fontSize = (10 * 1.25f).sp)
                            }
                            StatusPill("LIVE", true)
                        }
                        if (assignedDutyGroups.isEmpty()) {
                            Text("No active duty groups assigned yet. Ask Admin to assign a group and switch it ON.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                        } else {
                            assignedDutyGroups.forEach { group ->
                                DutyGroupCard(
                                    group = group,
                                    expanded = expandedGroups.contains(group.key),
                                    onExpand = {
                                        expandedGroups = if (expandedGroups.contains(group.key)) expandedGroups - group.key else expandedGroups + group.key
                                    },
                                    onOpen = onOpenAssignedDutyGroups
                                )
                            }
                        }
                    }
                }
                "Today Schedule" -> GlassCard {
                    Text("TODAY'S PICKUP & DROP SCHEDULE", color = ZCabGold, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.Black)
                    Text("Open the duty schedule to view saved student timings and route stops.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                    DarkGlassAction("OPEN DUTY SCHEDULES", onOpenDutySchedules)
                }
                "Live Trip" -> GlassCard {
                    Text("LIVE TRIP MONITOR", color = ZCabGold, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.Black)
                    Text("Live GPS sharing starts only for an assigned active trip with location permission granted.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                    trips.take(4).forEach { TripSummary(it) }
                    DarkGlassAction("OPEN MY TRIPS", onOpenMyTrips)
                    DarkGlassAction("OPEN LIVE MAP", onOpenMap)
                }
                else -> GlassCard {
                    Text("TRIP HISTORY", color = ZCabGold, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.Black)
                    Text("Review completed journeys and trip records.", color = ZCabMuted, fontSize = (11 * 1.25f).sp)
                    DarkGlassAction("OPEN TRIP HISTORY", onOpenMyTrips)
                }
            }
        }

        // Nine-item quick dock. Each item is connected to an existing app action.
        Surface(
            color = ZCabGlassBlack,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, ZCabGold.copy(alpha = .55f)),
            modifier = Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(20.dp))
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    DockItem("⌂", "HOME") { activeTab = "Assigned Groups"; onOpenAssignedDutyGroups() }
                    DockItem("◷", "DUTY") { onOpenDutySchedules() }
                    DockItem("▦", "GROUPS") { onOpenAssignedDutyGroups() }
                    DockItem("♙", "STUDENTS") { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onOpenDutySchedules() }
                    DockItem("▶", "TRIP") { onOpenMyTrips() }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    DockItem("☎", "CALL") { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onCallFamily() }
                    DockItem("⌖", "NAVIGATE") { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onOpenMap() }
                    DockItem("▤", "REPORTS") { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onOpenMyTrips() }
                    DockItem("↻", "REFRESH") { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onRefresh() }
                }
            }
        }

        TextButton(onClick = { hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress); onSignOut() }, modifier = Modifier.fillMaxWidth()) {
            Text("SIGN OUT  •  SECURE ACCOUNT", color = ZCabMuted, fontSize = (10 * 1.25f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GlassCard(dark: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = if (dark) ZCabGlassBlack else ZCabGlassWhite,
        shape = RoundedCornerShape(21.dp),
        border = BorderStroke(1.dp, if (dark) Color.White.copy(alpha = .72f) else ZCabGlassBorder),
        modifier = Modifier.fillMaxWidth().shadow(7.dp, RoundedCornerShape(21.dp))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

@Composable
private fun MetricTile(title: String, value: String, hint: String, modifier: Modifier, goldValue: Boolean = false) {
    Surface(
        color = ZCabGlassWhite, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White),
        modifier = modifier.height(82.dp).shadow(4.dp, RoundedCornerShape(16.dp))
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.Center) {
            Text(title, color = ZCabMuted, fontSize = (7 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
            Text(value, color = if (goldValue) ZCabGold else ZCabText, fontSize = (20 * 1.25f).sp, fontWeight = FontWeight.Black)
            Text(hint, color = ZCabMuted, fontSize = (7 * 1.25f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickAction(icon: String, title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Surface(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }, color = ZCabGlassBlack, shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, ZCabGold.copy(alpha = .45f)), modifier = modifier) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(icon, color = ZCabGoldBright, fontSize = (17 * 1.25f).sp)
            Spacer(Modifier.width(6.dp))
            Text(title, color = Color.White, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun DarkGlassAction(text: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }, color = ZCabGlassBlack, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ZCabGold.copy(alpha = .55f)), modifier = Modifier.fillMaxWidth()) {
        Text(text, color = Color.White, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
    }
}

@Composable
private fun StatusPill(text: String, active: Boolean) {
    Surface(color = if (active) ZCabGreen.copy(alpha = .12f) else Color.LightGray, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, if (active) ZCabGreen else Color.Gray)) {
        Text(text, color = if (active) ZCabGreen else ZCabMuted, fontSize = (8 * 1.25f).sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
    }
}

@Composable
private fun DutyGroupCard(group: ZCabDutyGroupItem, expanded: Boolean, onExpand: () -> Unit, onOpen: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(color = Color(0xFFFFFFFF), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color.White), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = ZCabGold.copy(alpha = .15f), shape = RoundedCornerShape(10.dp)) {
                    Text("▣", color = ZCabGold, fontSize = (18 * 1.25f).sp, modifier = Modifier.padding(8.dp))
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(group.title, color = ZCabText, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
                    Text(group.subtitle, color = ZCabMuted, fontSize = (9 * 1.25f).sp)
                }
                StatusPill(if (group.enabled) "GROUP ON" else "GROUP OFF", group.enabled)
                TextButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onExpand() }) { Text(if (expanded) "⌃" else "⌄", color = ZCabInk, fontSize = (18 * 1.25f).sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TimingChip("PICKUP TIMING", group.pickupTimingEnabled)
                TimingChip("DROP TIMING", group.dropTimingEnabled)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onOpen() }, contentPadding = PaddingValues(0.dp)) { Text("EDIT", color = ZCabGold, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Black) }
            }
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("STUDENT / ROUTE DETAILS", color = ZCabMuted, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Bold)
                    Text("Open the group schedule for student names, saved pickup/drop times, call and navigation actions.", color = ZCabMuted, fontSize = (10 * 1.25f).sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        DarkGlassAction("VIEW STUDENTS & ROUTE", onOpen)
                    }
                    Text("Trip stages: Start Pickup  →  Arrived / Onboard  →  Mark Drop", color = ZCabMuted, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.Bold)
                    DarkGlassAction("OPEN ACTIVE TRIP CONTROLS", onOpen)
                }
            }
        }
    }
}

@Composable
private fun TimingChip(title: String, enabled: Boolean) {
    Surface(color = if (enabled) ZCabGreen.copy(alpha = .10f) else Color.LightGray.copy(alpha = .6f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, if (enabled) ZCabGreen.copy(alpha = .4f) else Color.Gray.copy(alpha = .3f))) {
        Text("$title  ${if (enabled) "ON" else "OFF"}", color = if (enabled) ZCabGreen else ZCabMuted, fontSize = (7 * 1.25f).sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp))
    }
}

@Composable
private fun StagePill(text: String, active: Boolean) {
    Surface(color = if (active) ZCabGlassBlack else Color.White.copy(alpha = .8f), shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, if (active) ZCabGold else Color.LightGray)) {
        Text(text, color = if (active) ZCabGoldBright else ZCabMuted, fontSize = (7 * 1.25f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(6.dp))
    }
}

@Composable
private fun TripSummary(trip: ZCabTripItem) {
    Surface(color = Color.White.copy(alpha = .75f), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color.White), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(trip.child, color = ZCabText, fontSize = (12 * 1.25f).sp, fontWeight = FontWeight.Bold)
            Text(trip.route, color = ZCabMuted, fontSize = (10 * 1.25f).sp)
            Text("Pickup: ${trip.pickup}  •  Driver: ${trip.driver.ifBlank { "Not assigned" }}", color = ZCabMuted, fontSize = (9 * 1.25f).sp)
            Text("STATUS • ${trip.status}", color = ZCabGreen, fontSize = (9 * 1.25f).sp, fontWeight = FontWeight.ExtraBold)
            if (trip.update.isNotBlank()) Text(trip.update, color = ZCabMuted, fontSize = (9 * 1.25f).sp)
        }
    }
}

@Composable
private fun DockItem(icon: String, title: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }, color = Color.Transparent, shape = RoundedCornerShape(10.dp), modifier = Modifier.width(68.dp)) {
        Column(Modifier.padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(icon, color = ZCabGoldBright, fontSize = (18 * 1.25f).sp, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, fontSize = (7 * 1.25f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
