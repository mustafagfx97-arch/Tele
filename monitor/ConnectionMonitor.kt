package dev.minios.tgwsproxy.ui.screens

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.minios.tgwsproxy.proxy.ProxyStats
import dev.minios.tgwsproxy.proxy.MtProtoConstants
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

data class MonitorSnapshot(
    val state: String,
    val runningMs: Long,
    val transitionMs: Long,
    val stoppedMs: Long,
    val restarts: Int,
    val recovered: Int,
    val automaticAttempts: Int,
    val automaticRecovered: Int,
    val unexpectedStops: Int,
    val networkChanges: Int,
    val networkLosses: Int,
    val unknownGaps: Int,
    val history: List<Pair<Long, String>>,
)

/** Passive event accounting. No probes, timers, wake locks or remote telemetry. */
object ConnectionMonitor {
    private lateinit var prefs: SharedPreferences
    private var initialized = false
    private var state = "STOPPED"
    private var since = 0L
    private var running = 0L
    private var transition = 0L
    private var stopped = 0L
    private var restarts = 0
    private var recovered = 0
    private var automaticAttempts = 0
    private var automaticRecovered = 0
    private var unexpectedStops = 0
    private var networkChanges = 0
    private var networkLosses = 0
    private var unknownGaps = 0
    private var pendingAutomatic = false
    private var tracking = false
    private val history = ArrayDeque<Pair<Long, String>>()

    private fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences("telebridge_monitor_v1", Context.MODE_PRIVATE)
        running = prefs.getLong("running", 0)
        transition = prefs.getLong("transition", 0)
        stopped = prefs.getLong("stopped", 0)
        restarts = prefs.getInt("restarts", 0)
        recovered = prefs.getInt("recovered", 0)
        automaticAttempts = prefs.getInt("automaticAttempts", 0)
        automaticRecovered = prefs.getInt("automaticRecovered", 0)
        unexpectedStops = prefs.getInt("unexpectedStops", 0)
        networkChanges = prefs.getInt("networkChanges", 0)
        networkLosses = prefs.getInt("networkLosses", 0)
        unknownGaps = prefs.getInt("unknownGaps", 0)
        try {
            val a = JSONArray(prefs.getString("history", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val item = a.getJSONObject(i)
                history.addLast(item.getLong("at") to item.getString("label"))
            }
        } catch (_: Exception) { history.clear() }
        if (prefs.getBoolean("tracking", false)) {
            unknownGaps++
            add("New app process — preceding interval not measured")
        }
        since = SystemClock.elapsedRealtime()
        initialized = true
        persist()
    }

    private fun add(label: String) {
        history.addLast(System.currentTimeMillis() to label)
        while (history.size > 40) history.removeFirst()
    }

    private fun persist() {
        val a = JSONArray()
        history.forEach { (at, label) -> a.put(JSONObject().put("at", at).put("label", label)) }
        prefs.edit().putLong("running", running).putLong("transition", transition)
            .putLong("stopped", stopped).putInt("restarts", restarts)
            .putInt("recovered", recovered).putInt("automaticAttempts", automaticAttempts)
            .putInt("automaticRecovered", automaticRecovered).putInt("unexpectedStops", unexpectedStops)
            .putInt("networkChanges", networkChanges).putInt("networkLosses", networkLosses)
            .putInt("unknownGaps", unknownGaps).putBoolean("tracking", tracking)
            .putString("history", a.toString()).apply()
    }

    private fun elapsed(now: Long): Long = if (tracking) (now - since).coerceAtLeast(0) else 0

    @Synchronized
    fun stateChanged(context: Context, next: String, automatic: Boolean = false) {
        init(context)
        if (state == next) return
        val now = SystemClock.elapsedRealtime()
        val duration = elapsed(now)
        when (state) {
            "RUNNING" -> running += duration
            "STARTING", "RESTARTING" -> transition += duration
            else -> stopped += duration
        }
        if (next == "RESTARTING") {
            restarts++
            pendingAutomatic = automatic
            if (automatic) automaticAttempts++
        }
        if (next == "RUNNING" && state == "RESTARTING") {
            recovered++
            if (pendingAutomatic) automaticRecovered++
            pendingAutomatic = false
        }
        if (next == "STOPPED") {
            if (state in setOf("RUNNING", "RESTARTING", "STARTING")) unexpectedStops++
            pendingAutomatic = false
        }
        state = next
        since = now
        tracking = true
        add(if (next == "RESTARTING" && automatic) "Automatic restart" else next.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() })
        persist()
    }

    @Synchronized
    fun networkEvent(context: Context, lost: Boolean) {
        init(context)
        if (lost) networkLosses++ else networkChanges++
        add(if (lost) "Default network lost" else "Default network switched")
        persist()
    }

    @Synchronized
    fun snapshot(context: Context): MonitorSnapshot {
        init(context)
        val extra = elapsed(SystemClock.elapsedRealtime())
        return MonitorSnapshot(
            state, running + if (state == "RUNNING") extra else 0L,
            transition + if (state in setOf("STARTING", "RESTARTING")) extra else 0L,
            stopped + if (state in setOf("STOPPED", "STOPPING")) extra else 0L,
            restarts, recovered, automaticAttempts, automaticRecovered, unexpectedStops,
            networkChanges, networkLosses, unknownGaps, history.toList().asReversed()
        )
    }

    @Synchronized
    fun reset(context: Context) {
        init(context)
        running = 0; transition = 0; stopped = 0
        restarts = 0; recovered = 0; automaticAttempts = 0; automaticRecovered = 0
        unexpectedStops = 0; networkChanges = 0; networkLosses = 0; unknownGaps = 0
        pendingAutomatic = false
        history.clear()
        since = SystemClock.elapsedRealtime()
        add("Monitoring reset — current state: " + state)
        persist()
    }
}

private fun duration(ms: Long): String {
    val sec = ms / 1000
    return "%dh %02dm %02ds".format(Locale.ROOT, sec / 3600, (sec / 60) % 60, sec % 60)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionMonitorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var sample by remember { mutableStateOf(ConnectionMonitor.snapshot(context)) }
    var stats by remember { mutableStateOf(ProxyStats.snapshot()) }
    var confirmReset by remember { mutableStateOf(false) }
    // Screen-only refresh. Android pauses it when the activity is no longer visible.
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                sample = ConnectionMonitor.snapshot(context)
                stats = ProxyStats.snapshot()
                delay(15_000)
            }
        }
    }
    BackHandler(onBack = onBack)
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset monitoring history?") },
        text = { Text("This clears local monitor counters only. It will not restart the proxy.") },
        confirmButton = { TextButton(onClick = {
            ConnectionMonitor.reset(context)
            sample = ConnectionMonitor.snapshot(context)
            confirmReset = false
        }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
    Scaffold(topBar = { TopAppBar(title = { Text("Connection Monitor") }, navigationIcon = {
        TextButton(onClick = onBack) { Text("Back") }
    }, actions = { TextButton(onClick = { confirmReset = true }) { Text("Reset") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("PASSIVE MONITOR", style = MaterialTheme.typography.labelMedium)
            Text(if (sample.state == "RUNNING") "Proxy running" else sample.state, style = MaterialTheme.typography.headlineSmall)
            val denominator = sample.runningMs + sample.transitionMs
            val share = if (denominator > 0) "%.1f%%".format(Locale.ROOT, 100.0 * sample.runningMs / denominator) else "Not measured"
            MonitorCard("Observed service availability", listOf(
                "Running time" to duration(sample.runningMs),
                "Starting / restarting" to duration(sample.transitionMs),
                "Stopped / stopping" to duration(sample.stoppedMs),
                "Running share of running + transition time" to share,
                "Unmeasured process gaps" to sample.unknownGaps.toString()
            ))
            MonitorCard("Recovery events", listOf(
                "Runtime restarts" to sample.restarts.toString(),
                "Restarts reaching running state" to sample.recovered.toString(),
                "Automatic restart successes / attempts" to "${sample.automaticRecovered} / ${sample.automaticAttempts}",
                "Unexpected stops / failed starts" to sample.unexpectedStops.toString(),
                "Default network switches" to sample.networkChanges.toString(),
                "Default network losses" to sample.networkLosses.toString()
            ))
            MonitorCard("Current / last proxy runtime (resets on restart)", listOf(
                "Client connections" to stats.connectionsTotal.toString(),
                "Active connections" to stats.connectionsActive.toString(),
                "WebSocket errors" to stats.wsErrors.toString(),
                "Rejected connections" to stats.connectionsBad.toString(),
                "Upload" to MtProtoConstants.humanBytes(stats.bytesUp),
                "Download" to MtProtoConstants.humanBytes(stats.bytesDown)
            ))
            Text("Recent events (local only)", style = MaterialTheme.typography.titleMedium)
            if (sample.history.isEmpty()) Text("No events yet")
            sample.history.forEach { (time, label) ->
                Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time)) + "  ·  " + label,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("No added network probes or background polling. The displayed share excludes stopped time and unmeasured process gaps. A running proxy does not prove Telegram delivery. Abrupt app termination may lose the final unfinished interval. Byte counts describe proxied payload, not total mobile data or battery use.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MonitorCard(title: String, rows: List<Pair<String, String>>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
