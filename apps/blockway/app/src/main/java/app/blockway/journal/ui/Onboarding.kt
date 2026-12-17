package app.blockway.journal.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blockway.journal.data.Store
import app.blockway.journal.email.Secrets
import app.blockway.journal.game.Game
import java.time.LocalDate

/** First run: meet the companions, say your name, learn what your parents see, then a grown-up sets a PIN. */
@Composable
fun Onboarding(store: Store) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(app.blockway.journal.BuildConfig.PRESET_CHILD_NAME) }
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val s by store.state.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 24.dp)) {
            s.subjects.forEachIndexed { i, sub -> Companion(sub, 1, 6.dp, phase = i) }
        }
        when (step) {
            0 -> {
                T("Welcome to Duggu's Journal", head(32.sp), align = TextAlign.Center)
                T("Go on study trips to dig up ore. Craft gear in the workshop. Your companions grow with every subject you study, and they never get sad if you miss a day.",
                    body(16.sp, 700, C.muted), align = TextAlign.Center)
                BigButton("Let's go") { step = 1 }
            }
            1 -> {
                T("What's your name, crafter?", head(28.sp), align = TextAlign.Center)
                Field(name, { name = it.take(20) }, Modifier.fillMaxWidth(), placeholder = "Your first name")
                BigButton("Next", enabled = name.isNotBlank()) { step = 2 }
            }
            2 -> {
                T("The deal with your parents", head(28.sp), align = TextAlign.Center)
                Panel {
                    T("Every evening Duggu's Journal emails your parents:", body(15.sp, 800))
                    listOf("What you studied and how well you get it", "Your homework quests", "Your Builder's log", "Your screen time").forEach {
                        T("•  $it", body(15.sp, 700, C.muted))
                    }
                    T("That's how they know when to help and when to cheer. Nothing goes anywhere else.", body(15.sp, 700))
                }
                if (isPreset) BigButton("Got it") { applyPreset(store); step = 4 }
                else BigButton("Got it. Hand to a grown-up") { step = 3 }
            }
            4 -> GmailConnect(store, onDone = { step = 5 })
            5 -> PhoneSwitches {
                applyPreset(store)
                store.update {
                    it.copy(onboarded = true, installDate = it.installDate.ifBlank { LocalDate.now().toString() },
                        settings = it.settings.copy(childName = name.trim()), xp = it.xp + 5)
                }
                app.blockway.journal.alarms.Alarms.scheduleDigest(ctx)
            }
            else -> {
                T(if (pin1.length < 4) "Grown-up: choose a 4-digit PIN" else "Type the PIN again", head(24.sp), align = TextAlign.Center)
                T("It protects the settings and emails. You'll set up email next.", body(14.sp, 700, C.muted), align = TextAlign.Center)
                if (pin1.length < 4) PinPad(pin1) { pin1 = it }
                else PinPad(pin2, error = pin2.length == 4 && pin2 != pin1) { p ->
                    pin2 = p
                    if (p.length == 4) {
                        if (p == pin1) {
                            val salt = Secrets.newSalt()
                            store.update {
                                it.copy(onboarded = true, installDate = it.installDate.ifBlank { LocalDate.now().toString() },
                                    settings = it.settings.copy(childName = name.trim(), pinSalt = salt, pinHash = Secrets.hashPin(p, salt)),
                                    quests = it.quests, xp = it.xp + 5)
                            }
                        } else { pin1 = ""; pin2 = "" }
                    }
                }
                if (pin2.length == 4 && pin2 != pin1) T("Those didn't match. Start again.", body(14.sp, 800, C.orange))
            }
        }
    }
}
