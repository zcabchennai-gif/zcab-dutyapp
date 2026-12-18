package com.zcab.app

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZCabPageBg = Color(0xFFF5FFF9)
private val ZCabWhite = Color(0xFFFFFFFF)
private val ZCabGreen = Color(0xFF00D66B)
private val ZCabGreenLight = Color(0xFFE3F8EC)
private val ZCabBlack = Color(0xFF063B25)
private val ZCabMuted = Color(0xFF456B57)
private val ZCabBorder = Color(0xFF16B86A)
private val ZCabRed = Color(0xFFE53935)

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

data class ZCabDutyGroupItem(val key: String, val title: String, val subtitle: String, val enabled: Boolean)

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
    onOpenDutyHistory: () -> Unit,
    onCallAdmin: () -> Unit,
    onWhatsAppAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var page by remember { mutableStateOf(if (isAdmin) "hub" else if (userRole.equals("parent", true) || userRole.equals("student", true)) "parent" else "driver") }
    var tripsExpanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val pending = users.count { it.role.equals("pending", true) }

    BackHandler(enabled = page != "hub" && page != "parent") { page = "hub" }

    Column(
        Modifier.fillMaxSize().background(ZCabPageBg).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(color = Color(0xE6FFFFFF), shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ZCabBorder), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page == "hub") {
                    Image(
                        painter = painterResource(id = R.drawable.zcab_launcher_green_brown),
                        contentDescription = "Z-CAB emerald logo",
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Z-CAB", color = ZCabBlack, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("SCHOOL • COLLEGE • TRANSPORT", color = ZCabBlack, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Welcome, $userName  •  ${userRole.uppercase()}", color = ZCabMuted, fontSize = 12.sp)
                }
                Text(planLabel, color = ZCabBlack, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        when (page) {
            "hub" -> {
                Text("WORKSPACE CENTRE", color = ZCabBlack, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("Choose a separate workspace. Admin and Driver controls stay independent.", color = ZCabMuted, fontSize = 12.sp)
                WorkspaceSquare("ADMIN", "Duty assignment and fleet controls", "▦", "Manage fleet", onClick = { page = "admin" })
                WorkspaceSquare("DRIVER", "Assigned groups and student journeys", "🚐", "Daily operations", onClick = { page = "driver" })
                WorkspaceSquare("APPROVAL CENTRE", "Parent, student, driver and booking approvals", "✓", "$pending pending", onClick = { page = "approvals" })
                ActionButton("SIGN OUT", onSignOut, Modifier.fillMaxWidth())
            }
            "admin" -> {
                PageHeader("ADMIN WORKSPACE", "Duty assignment, group controls and fleet overview", onBack = { page = "hub" })
                WorkspaceAction("DUTY GROUP MANAGEMENT", "Assign drivers and manage separate duty schedules", onManageDutyGroups)
                WorkspaceAction("DUTY HISTORY & BACKUP", "Review saved student pickup/drop history and backups", onOpenDutyHistory)
                WorkspaceAction("ALL CLOUD TRIPS", "Monitor assigned journeys and trip status", onAllTrips)
                WorkspaceAction("CALL Z-CAB SUPPORT", "Contact support by phone", onCallAdmin)
                WorkspaceAction("WHATSAPP Z-CAB SUPPORT", "Message support", onWhatsAppAdmin)
                Text("Fleet trips • ${trips.size}", color = ZCabBlack, fontWeight = FontWeight.Bold)
                if (tripsExpanded) trips.forEach { TripSummary(it) }
                ActionButton(if (tripsExpanded) "HIDE TRIP SUMMARY" else "SHOW TRIP SUMMARY", { tripsExpanded = !tripsExpanded }, Modifier.fillMaxWidth())
            }
            "approvals" -> {
                PageHeader("APPROVAL CENTRE", "All approval tasks are kept on this dedicated page", onBack = { page = "hub" })
                WorkspaceAction("ACCOUNT APPROVALS • $pending PENDING", "Approve Parent, College Student and Driver registrations", onOpenUserApprovals)
                WorkspaceAction("BOOKING APPROVALS", "Review School, College and Office transport requests", onOpenBookingApprovals)
            }
            "driver" -> {
                PageHeader("DRIVER WORKSPACE", "Assigned duties in Admin-defined order", onBack = if (isAdmin) ({ page = "hub" }) else null)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(userName, color = ZCabBlack, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Driver ID: $driverId", color = ZCabMuted, fontSize = 11.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (isDutyOn) "DUTY ON" else "DUTY OFF", color = ZCabBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        val touchHaptic = LocalHapticFeedback.current
                        Switch(checked = isDutyOn, onCheckedChange = {
                            touchHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleDuty(it)
                        },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White, checkedTrackColor = ZCabGreen,
                                uncheckedThumbColor = Color.White, uncheckedTrackColor = ZCabRed,
                                checkedBorderColor = ZCabGreen, uncheckedBorderColor = ZCabRed
                            ))
                    }
                }
                WorkspaceAction("MY ASSIGNED DUTIES", "Open student roster, pickup and drop sequence", onOpenAssignedDutyGroups)
                WorkspaceAction("MY DUTY SCHEDULES", "View scheduled duty details", onOpenDutySchedules)
                WorkspaceAction("LIVE VEHICLE MAP", "Open live map when an assigned duty and permission allow", onOpenMap)
                WorkspaceAction("MY TRIPS", "Review your trip records", onOpenMyTrips)
                WorkspaceAction("WHATSAPP SUPPORT", "Message Z-CAB support", onWhatsAppAdmin)
                Text("ASSIGNED DUTY GROUPS", color = ZCabBlack, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                if (assignedDutyGroups.isEmpty()) {
                    InfoCard("No duties assigned yet", "Ask Admin to assign a duty group to your driver account.")
                } else {
                    assignedDutyGroups.forEach { group ->
                        Surface(color = Color(0xE6F0FFF6), shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ZCabBorder), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(group.title, color = ZCabBlack, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(group.subtitle, color = ZCabMuted, fontSize = 11.sp)
                                Text(if (group.enabled) "ASSIGNED • ON" else "ASSIGNED • OFF",
                                    color = ZCabBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            "parent" -> {
                PageHeader("PARENT WORKSPACE", "Booking and child journey information", onBack = null)
                WorkspaceAction("BOOK SCHOOL / COLLEGE / OFFICE TRANSPORT", "Create a transport request", onOpenBooking)
                WorkspaceAction("MY CHILD'S JOURNEYS", "View bookings and journey updates", onOpenMyTrips)
                WorkspaceAction("LIVE VEHICLE MAP", "View a linked child's live vehicle when shared", onOpenMap)
                WorkspaceAction("CALL Z-CAB SUPPORT", "Contact support", onCallAdmin)
            }
        }
        if (page != "hub" && page != "parent") {
            Text("SECURE ACCOUNT • ${userRole.lowercase()}", color = ZCabMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun WorkspaceSquare(title: String, subtitle: String, symbol: String, detail: String, onClick: () -> Unit) {
    Surface(color = Color(0xDDF0FFF6), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, ZCabBorder),
        modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp).zCabHapticClickable(onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = ZCabGreen.copy(alpha = 0.10f), shape = RoundedCornerShape(11.dp)) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Text(symbol, color = ZCabGreen, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = ZCabBlack, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = ZCabMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(detail.uppercase(), color = ZCabGreen, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text("›", color = ZCabGreen, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String, onBack: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (onBack != null) {
            Surface(color = Color(0xFFDDF5E7), shape = RoundedCornerShape(10.dp), modifier = Modifier.zCabHapticClickable { onBack() }) {
                Text("←  BACK TO WORKSPACE CENTRE", color = ZCabBlack, fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title == "ADMIN WORKSPACE") {
                Image(
                    painter = painterResource(id = R.drawable.zcab_launcher_green_brown),
                    contentDescription = "Z-CAB Admin Workspace logo",
                    modifier = Modifier.size(48.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = ZCabBlack, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = ZCabMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun WorkspaceAction(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(color = Color(0xE6F0FFF6), shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, ZCabBorder), modifier = Modifier.fillMaxWidth().zCabHapticClickable(onClick)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = ZCabBlack, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = ZCabMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun InfoCard(title: String, message: String) {
    Surface(color = Color(0xE6F0FFF6), shape = RoundedCornerShape(11.dp), border = BorderStroke(1.dp, ZCabBorder),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = ZCabBlack, fontWeight = FontWeight.Bold)
            Text(message, color = ZCabMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TripSummary(trip: ZCabTripItem) {
    InfoCard(trip.child, "${trip.route} • Pickup: ${trip.pickup} • Driver: ${trip.driver.ifBlank { "Not assigned" }} • ${trip.status}")
}

@Composable
private fun ActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val touchHaptic = LocalHapticFeedback.current
    Button(onClick = {
        touchHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
    }, modifier = modifier.heightIn(min = 44.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGreen, contentColor = Color(0xFF063B25)),
        shape = RoundedCornerShape(10.dp)) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}


private fun Modifier.zCabHapticClickable(onClick: () -> Unit): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    clickable {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
    }
}
