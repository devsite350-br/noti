@file:OptIn(ExperimentalMaterial3Api::class)

package dev.noti.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.noti.app.notiApp
import dev.noti.app.util.SystemSetup

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.notiApp.prefs

    var hasAccess by remember { mutableStateOf(SystemSetup.hasNotificationAccess(context)) }
    var batteryOk by remember { mutableStateOf(SystemSetup.isIgnoringBatteryOptimizations(context)) }
    var autostartDetected by remember { mutableStateOf(SystemSetup.xiaomiAutostartEnabled(context)) }
    var autostartConfirmed by remember { mutableStateOf(prefs.autostartConfirmed) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = SystemSetup.hasNotificationAccess(context)
        batteryOk = SystemSetup.isIgnoringBatteryOptimizations(context)
        autostartDetected = SystemSetup.xiaomiAutostartEnabled(context)
        if (hasAccess) SystemSetup.requestRebind(context)
    }

    val isXiaomi = SystemSetup.isXiaomi

    Scaffold(
        topBar = { TopAppBar(title = { Text("הגדרה ראשונית") }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "כדי לשמור את כל ההתראות, גם אלה שמחקת, האפליקציה צריכה כמה הרשאות." +
                    if (isXiaomi) " ב-HyperOS חשוב לעבור על כל השלבים, אחרת המערכת עלולה לעצור את האפליקציה ברקע." else "",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "הכל נשמר רק בטלפון. לאפליקציה אין בכלל הרשאת אינטרנט, אין פרסומות ואין שרת.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            StepCard(
                number = 1,
                title = "גישה להתראות",
                done = hasAccess,
                description = "במסך שייפתח, מצא את \"נוטי\" והפעל את המתג. זו ההרשאה שמאפשרת לשמור את ההתראות.",
            ) {
                Button(onClick = { SystemSetup.openNotificationAccess(context) }) {
                    Text(if (hasAccess) "פתח שוב את ההגדרה" else "פתח הגדרות גישה להתראות")
                }
                if (!hasAccess) {
                    if (isXiaomi) {
                        Hint(
                            "מופיעה ההודעה \"האפליקציה לא תקבל גישה\"? זו חסימה של אנדרואיד לאפליקציות שהותקנו מקובץ APK, " +
                                "וב-HyperOS אין דרך לשחרר אותה מההגדרות. הפתרון: להסיר את האפליקציה ולהתקין אותה מחדש " +
                                "דרך אפליקציית SAI (Split APKs Installer) מ-Play Store. גם עדכונים כדאי להתקין דרך SAI."
                        )
                    } else {
                        Hint(
                            "המתג אפור או מופיעה ההודעה \"האפליקציה לא תקבל גישה\"? זה קורה כשמתקינים מקובץ APK. " +
                                "פתח את פרטי האפליקציה, לחץ על ⋮ למעלה ובחר \"אפשר הגדרות מוגבלות\" (Allow restricted settings), ואז נסה שוב."
                        )
                        OutlinedButton(onClick = { SystemSetup.openAppDetails(context) }) {
                            Text("פרטי האפליקציה")
                        }
                    }
                }
            }

            StepCard(
                number = 2,
                title = "החרגה מאופטימיזציית סוללה",
                done = batteryOk,
                description = "בלי זה המערכת עלולה להרדים את האפליקציה, ואז התראות לא יישמרו. אשר את הבקשה שתופיע.",
            ) {
                Button(onClick = { SystemSetup.requestIgnoreBatteryOptimizations(context) }) {
                    Text(if (batteryOk) "פתח שוב" else "בקש החרגה")
                }
                if (isXiaomi) {
                    Hint("ב-HyperOS יש גם הגדרת חיסכון בסוללה נפרדת לכל אפליקציה. בחר שם \"ללא הגבלות\" (No restrictions).")
                    OutlinedButton(onClick = { SystemSetup.openXiaomiBatterySaver(context) }) {
                        Text("חיסכון בסוללה של HyperOS")
                    }
                }
            }

            if (isXiaomi) {
                val autostartDone = autostartDetected ?: autostartConfirmed
                StepCard(
                    number = 3,
                    title = "הפעלה אוטומטית (Autostart)",
                    done = autostartDone,
                    description = "ב-HyperOS אפליקציה בלי Autostart לא תעלה מחדש אחרי הפעלה מחדש של הטלפון או אחרי שהמערכת סגרה אותה.\n" +
                        "הדרך: הגדרות ← אפליקציות ← ניהול אפליקציות ← נוטי ← הפעל את \"הפעלה אוטומטית\" (Autostart).",
                ) {
                    Button(onClick = { SystemSetup.openAutostart(context) }) {
                        Text("פתח הגדרות Autostart")
                    }
                    Hint("אם נפתחה רשימת אפליקציות, מצא בה את \"נוטי\" והפעל את המתג. אם נפתחו פרטי האפליקציה, חפש שם \"הפעלה אוטומטית\".")
                    if (autostartDetected == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = autostartConfirmed,
                                onCheckedChange = {
                                    autostartConfirmed = it
                                    prefs.autostartConfirmed = it
                                },
                            )
                            Text("הפעלתי את Autostart", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("מומלץ: נעילה במסך האחרונות", fontWeight = FontWeight.SemiBold)
                            Text(
                                "פתח את מסך האפליקציות האחרונות, לחץ לחיצה ארוכה על \"נוטי\" ובחר נעילה. " +
                                    "כך HyperOS לא יסגור אותה כשמנקים את הזיכרון.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDone,
                enabled = hasAccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("המשך להיסטוריה")
            }
            if (!hasAccess) {
                Text(
                    "כדי להמשיך צריך לפחות גישה להתראות (שלב 1).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StepCard(
    number: Int,
    title: String,
    done: Boolean,
    description: String,
    actions: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBadge(number, done)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    if (done) "מופעל" else "לא מופעל",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text(description, style = MaterialTheme.typography.bodyMedium)
            actions()
        }
    }
}

@Composable
private fun StepBadge(number: Int, done: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(32.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (done) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text("$number", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
