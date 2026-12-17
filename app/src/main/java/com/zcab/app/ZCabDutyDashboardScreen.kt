package com.zcab.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZCabBlack = Color(0xFFF7FAF8)
private val ZCabCardBg = Color(0xFFFFFFFF)
private val ZCabInnerCardBg = Color(0xFFEAF5EE)
private val ZCabGold = Color(0xFF16834B)
private val ZCabGoldText = Color(0xFFFFFFFF)
private val ZCabBorder = Color(0xFFB8D8C4)
private val ZCabGreen = Color(0xFF209656)
private val ZCabMuted = Color(0xFF5B6960)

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
    onCallAdmin: () -> Unit,
    onWhatsAppAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var adminExpanded by remember { mutableStateOf(true) }
    var tripsExpanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val drivers = users.count { it.role.equals("driver", true) }
    val parents = users.count { it.role.equals("parent", true) }
    val pending = users.count { it.role.equals("pending", true) }

    Column(
        Modifier.fillMaxSize()
            .background(ZCabBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = ZCabCardBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, ZCabBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Z-CAB", color = ZCabGold, fontSize = 23.sp, fontWeight = FontWeight.Black)
                    Text(if (isAdmin) "ONE DASHBOARD • DRIVER + ADMIN" else "DRIVER DUTY DASHBOARD",
                        color = Color(0xFF1C2B22), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Welcome, $userName • ${userRole.uppercase()}",
                        color = ZCabMuted, fontSize = 13.sp)
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = { adminExpanded = !adminExpanded },
                        border = BorderStroke(1.dp, ZCabGold),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (adminExpanded) ZCabInnerCardBg else ZCabGold,
                            contentColor = if (adminExpanded) ZCabGold else ZCabGoldText
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(if (adminExpanded) "HIDE ADMIN" else "SHOW ADMIN",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isAdmin) {
            AnimatedVisibility(visible = adminExpanded) {
                Surface(
                    color = ZCabCardBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ZCabBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ADMIN WORKSPACE", color = ZCabGold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Review new Parent and Driver registrations separately from transport booking requests.", color = ZCabMuted, fontSize = 12.sp)
                        val pendingAccounts = users.count { it.role.equals("pending", true) }
                        CompactGoldActionButton(
                            "USER APPROVALS • PENDING (${pendingAccounts})",
                            onOpenUserApprovals,
                            Modifier.fillMaxWidth()
                        )
                        CompactGoldActionButton("BOOKING APPROVALS • SCHOOL / COLLEGE / OFFICE", onOpenBookingApprovals, Modifier.fillMaxWidth())
                        CompactGoldActionButton("DUTY GROUP MANAGEMENT • SCHEDULES & STUDENTS", onManageDutyGroups, Modifier.fillMaxWidth())
                        CompactGoldActionButton(
                            if (tripsExpanded) "HIDE ALL TRIPS ▲" else "SHOW ALL TRIPS ▼",
                            { tripsExpanded = !tripsExpanded },
                            Modifier.fillMaxWidth()
                        )
                        if (tripsExpanded) {
                            Text("ALL CLOUD TRIPS • ${trips.size}", color = ZCabGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            if (trips.isEmpty()) {
                                Text("No cloud trips found yet.", color = ZCabMuted, fontSize = 13.sp)
                            } else {
                                trips.forEach { trip ->
                                    Surface(
                                        color = ZCabInnerCardBg,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, ZCabBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(trip.child, color = Color(0xFF111827), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text(trip.route, color = ZCabMuted, fontSize = 12.sp)
                                            Text("Pickup: ${trip.pickup}", color = ZCabMuted, fontSize = 12.sp)
                                            Text("Driver: ${trip.driver.ifBlank { "Not assigned" }}", color = ZCabMuted, fontSize = 12.sp)
                                            Text("Status: ${trip.status}", color = ZCabGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            if (trip.update.isNotBlank()) Text(trip.update, color = ZCabMuted, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = ZCabInnerCardBg,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, ZCabGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Z-CAB FLEET STATUS", color = ZCabMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(planLabel, color = ZCabGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Surface(
            color = ZCabCardBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, ZCabBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (userRole.equals("parent", true)) "PARENT WORKSPACE" else "DRIVER WORKSPACE", color = ZCabGold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Text(userName, color = Color(0xFF111827), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        if (!userRole.equals("parent", true)) {
                            Text("Driver ID: $driverId", color = ZCabMuted, fontSize = 12.sp)
                            Text(if (isDutyOn) "DUTY ON" else "DUTY OFF",
                                color = if (isDutyOn) ZCabGreen else ZCabMuted,
                                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        } else {
                            Text("BOOKING & JOURNEY MANAGEMENT", color = ZCabMuted, fontSize = 12.sp)
                        }
                    }
                    if (!userRole.equals("parent", true)) {
                        Button(
                            onClick = { onToggleDuty(!isDutyOn) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDutyOn) ZCabGold else ZCabInnerCardBg,
                                contentColor = if (isDutyOn) ZCabGoldText else Color(0xFF111827)
                            ),
                            border = BorderStroke(1.dp, ZCabGold),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text(if (isDutyOn) "ON •" else "OFF ◦", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                if (userRole.equals("parent", true)) {
                    GoldActionButton("BOOK SCHOOL • COLLEGE • OFFICE TRANSPORT", onOpenBooking, Modifier.fillMaxWidth())
                    GoldActionButton("MY CHILD'S JOURNEYS", onOpenMyTrips, Modifier.fillMaxWidth())
                    GoldActionButton("LIVE VEHICLE MAP • MY CHILDREN", onOpenMap, Modifier.fillMaxWidth())
                    GoldActionButton("HELP • CALL ADMIN 9940071351", onCallAdmin, Modifier.fillMaxWidth())
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldActionButton("LIVE VEHICLE MAP", onOpenMap, Modifier.weight(1f))
                        GoldActionButton("MY TRIPS", onOpenMyTrips, Modifier.weight(1f))
                    }
                    GoldActionButton("MY ASSIGNED DUTY GROUPS • PICKUP & DROP", onOpenDutySchedules, Modifier.fillMaxWidth())
                    GoldActionButton("HELP • MESSAGE Z-CAB ON WHATSAPP", onWhatsAppAdmin, Modifier.fillMaxWidth())
                    Surface(
                        color = ZCabInnerCardBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ZCabBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MY ASSIGNED DUTY GROUPS", color = ZCabGold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text("All groups assigned to your account. Each group's ON/OFF status is shown separately.", color = ZCabMuted, fontSize = 11.sp)
                            if (assignedDutyGroups.isEmpty()) {
                                Text("No active duty groups assigned yet. Ask Admin to assign you to a group and switch it ON.", color = ZCabMuted, fontSize = 12.sp)
                            } else {
                                assignedDutyGroups.forEach { group ->
                                    Surface(
                                        color = if (group.enabled) Color(0xFFFFFFFF) else Color(0xFFFFEEEE),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, if (group.enabled) ZCabBorder else Color(0xFFE05252)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(group.title, color = Color(0xFF111827), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Text(group.subtitle, color = ZCabMuted, fontSize = 11.sp)
                                            Text(if (group.enabled) "● ASSIGNED • DUTY ON" else "● ASSIGNED • DUTY OFF",
                                                color = if (group.enabled) ZCabGreen else Color(0xFFC62828),
                                                fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                            OutlinedButton(onClick = onOpenAssignedDutyGroups,
                                                border = BorderStroke(1.dp, ZCabGold),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ZCabGold),
                                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                                Text("VIEW STUDENTS & PICKUP", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text("Location sharing starts with an assigned trip and required permission.", color = ZCabMuted, fontSize = 11.sp)
                }
            }
        }

        GoldActionButton("SIGN OUT", onSignOut, Modifier.fillMaxWidth())
        Text("SECURE ACCOUNT • Role: ${userRole.lowercase()}", color = ZCabMuted, fontSize = 11.sp)
    }
}


@Composable
private fun CompactGoldActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGold, contentColor = ZCabGoldText),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
        modifier = modifier.height(36.dp)
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.1.sp)
    }
}

@Composable
private fun GoldActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGold, contentColor = ZCabGoldText),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier.height(42.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp)
    }
}
