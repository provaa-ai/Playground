package app.blockway.journal.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blockway.journal.BuildConfig
import app.blockway.journal.alarms.Alarms
import app.blockway.journal.data.Store
import app.blockway.journal.email.DigestSender
import app.blockway.journal.email.Secrets
import app.blockway.journal.screentime.ScreenTime
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** True when this build came with the parent's settings and PIN already filled in. */
val isPreset: Boolean get() = BuildConfig.PRESET_PIN_HASH.isNotBlank()

/** Puts the built-in settings in place. Safe to call more than once. */
fun applyPreset(store: Store) {
    if (!isPreset) return
    store.update {
        it.copy(settings = it.settings.copy(
            parentEmails = listOf(BuildConfig.PRESET_PARENT_EMAIL, ""),
            senderEmail = BuildConfig.PRESET_SENDER_EMAIL,
            pinSalt = BuildConfig.PRESET_PIN_SALT, pinHash = BuildConfig.PRESET_PIN_HASH))
    }
}

/**
 * The child connects his own Gmail so the daily log can be sent from it.
 * Only the app password is asked for; where the email goes is fixed and behind the PIN.
 */
@Composable
fun GmailConnect(store: Store, onDone: () -> Unit, laterLabel: String = "I'll do this later") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by store.state.collectAsState()
    var sender by remember { mutableStateOf(s.settings.senderEmail) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }

    // When a parent has already chosen the sending account, he only pastes the code they sent him.
    val managed = s.settings.pinHash.isNotBlank() && s.settings.senderEmail.isNotBlank()
    if (managed) {
        T("Connect the email", head(28.sp))
        T("Your evening log is sent from the journal's own Gmail account. Your parent sent you a 16-letter code for it. Paste it below.",
            body(15.sp, 700, C.muted))
        Panel(Modifier.fillMaxWidth()) { T("Sending from", body(13.sp, 800, C.muted)); T(sender, body(15.sp, 800)) }
    } else {
        T("Connect your Gmail", head(28.sp))
        T("Duggu's Journal sends your evening log from a Gmail account. Google needs a special 16-letter app password for this. A normal Gmail password won't work here, and you should never type it into this app.",
            body(15.sp, 700, C.muted))
        Panel {
            T("1.  Make sure 2-Step Verification is on for the Google account (Google Account, then Security).", body(14.sp, 700))
            T("2.  Open the app-password page, sign in, type the name Duggu's Journal and tap Create.", body(14.sp, 700))
            T("3.  Copy the 16 letters Google shows and paste them below.", body(14.sp, 700))
            GhostButton("Open the app-password page", Modifier.fillMaxWidth()) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
        Field(sender, { sender = it.trim() }, Modifier.fillMaxWidth(), label = "Gmail address", keyboard = KeyboardType.Email)
    }
    Field(password, { password = it }, Modifier.fillMaxWidth(), label = if (managed) "The 16-letter code" else "App password (16 letters)", password = true, keyboard = KeyboardType.Password)
    result?.let { Panel(border = if (ok) C.lime else C.orange, bg = if (ok) C.limeBg else C.card) { T(it, body(14.sp, 700)) } }
    if (!ok) {
        BigButton(if (busy) "Checking..." else "Connect and send a test", Modifier.fillMaxWidth(),
            enabled = !busy && sender.contains("@") && password.replace(" ", "").length >= 16) {
            busy = true; result = null
            store.update { it.copy(settings = it.settings.copy(senderEmail = sender.lowercase())) }
            Secrets.setAppPassword(ctx, password)
            scope.launch {
                val err = withContext(Dispatchers.IO) { DigestSender.send(ctx, LocalDate.now(), test = true) }
                busy = false
                if (err == null) { ok = true; password = ""; Alarms.scheduleDigest(ctx); result = "Connected! A test email just went to your parent." }
                else result = "That didn't work: $err\nCheck the 16 letters and your internet, then try again." + if (managed) " If it still fails, ask your parent for a new code." else ""
            }
        }
        GhostButton(laterLabel, Modifier.fillMaxWidth(), color = C.muted) { onDone() }
    } else BigButton("Next", Modifier.fillMaxWidth()) { onDone() }
}

/** Screen-time permission and battery exemption, which only someone holding the phone can switch on. */
@Composable
fun PhoneSwitches(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var access by remember { mutableStateOf(ScreenTime.hasAccess(ctx)) }
    LaunchedEffect(Unit) { while (true) { access = ScreenTime.hasAccess(ctx); delay(1500) } }
    T("Two switches on your phone", head(28.sp))
    Panel(border = if (access) C.lime else C.border) {
        T((if (access) "Done: " else "1.  ") + "Screen time", head(18.sp, if (access) C.lime else C.text))
        T("Lets Duggu's Journal show you where your phone time goes. In the list, find Duggu's Journal and switch it on, then come back.", body(14.sp, 700, C.muted))
        if (!access) GhostButton("Open Usage access", Modifier.fillMaxWidth()) { ctx.startActivity(ScreenTime.accessIntent(ctx)) }
    }
    Panel {
        T("2.  Let Duggu's Journal wake up at night", head(18.sp))
        T("So the evening email goes out on time. Tap below, find Duggu's Journal and choose No restrictions. Then in Settings, Apps, Manage apps, Duggu's Journal, turn on Autostart.",
            body(14.sp, 700, C.muted))
        GhostButton("Open battery settings", Modifier.fillMaxWidth()) {
            runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
    BigButton("Start playing", Modifier.fillMaxWidth()) { onDone() }
}

/** Opened from camp when Gmail isn't connected yet. Needs no PIN: it can't change where the email goes. */
@Composable
fun ConnectScreen(nav: Nav) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BackTitle("Setup", nav)
        GmailConnect(nav.store, onDone = { nav.back() }, laterLabel = "Back to camp")
    }
}
