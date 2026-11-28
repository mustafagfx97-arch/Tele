#!/usr/bin/env python3
from pathlib import Path
import re, shutil
root=Path(__file__).resolve().parent.parent
src=root/'source'
pkg=src/'app/src/main/java/dev/minios/tgwsproxy'

def replace_once(s, old, new):
    if s.count(old)!=1: raise RuntimeError(f'Expected one match, found {s.count(old)}: {old}')
    return s.replace(old,new,1)

def edit(p, fn):
    p.write_text(fn(p.read_text(encoding='utf-8')),encoding='utf-8')

def service(s):
    s=replace_once(s,'class ProxyService : Service() {','''class ProxyService : Service() {
    private fun setMonitoredState(next: ProxyServiceState, automatic: Boolean = false) {
        _serviceState.value = next
        dev.minios.tgwsproxy.ui.screens.ConnectionMonitor.stateChanged(applicationContext, next.name, automatic)
    }
''')
    s=replace_once(s,'private fun requestRestart(resetAutomaticRoute: Boolean = true) {',
        'private fun requestRestart(resetAutomaticRoute: Boolean = true, automatic: Boolean = false) {')
    s=replace_once(s,'requestRestart(resetAutomaticRoute = false)','requestRestart(resetAutomaticRoute = false, automatic = true)')
    s=replace_once(s,'requestRestart(resetAutomaticRoute = true)','requestRestart(resetAutomaticRoute = true, automatic = true)')
    s,n=re.subn(r'_serviceState\.value = ProxyServiceState\.([A-Z]+)\b',lambda m: 'setMonitoredState(ProxyServiceState.'+m[1]+(', automatic' if m[1]=='RESTARTING' else '')+')',s)
    if n!=8: raise RuntimeError(f'Expected 8 service state assignments, got {n}')
    s=replace_once(s,'if (currentNetwork == network) currentNetwork = null','''if (currentNetwork == network) {
                    currentNetwork = null
                    dev.minios.tgwsproxy.ui.screens.ConnectionMonitor.networkEvent(applicationContext, lost = true)
                }''')
    s=replace_once(s,'DiagnosticLogger.event("network_changed", "transport" to transports)','''DiagnosticLogger.event("network_changed", "transport" to transports)
            dev.minios.tgwsproxy.ui.screens.ConnectionMonitor.networkEvent(applicationContext, lost = false)''')
    # Serialize monitor records with service state changes, including concurrent callbacks.
    s=replace_once(s,'    private fun setMonitoredState(', '    @Synchronized\n    private fun setMonitoredState(')
    return s

def activity(s):
    s=replace_once(s,'onOpenHelp = { currentScreen = Screen.Help },','onOpenHelp = { currentScreen = Screen.Help },\n                onOpenMonitor = { currentScreen = Screen.Monitor },')
    s=replace_once(s,'        Screen.Help -> {','''        Screen.Monitor -> {
            dev.minios.tgwsproxy.ui.screens.ConnectionMonitorScreen(onBack = { currentScreen = Screen.Main })
        }
        Screen.Help -> {''')
    return replace_once(s,'private enum class Screen { Main, Settings, About, Logs, Help }','private enum class Screen { Main, Settings, About, Logs, Help, Monitor }')

def main_screen(s):
    s=replace_once(s,'    onOpenHelp: () -> Unit,','    onOpenHelp: () -> Unit,\n    onOpenMonitor: () -> Unit,')
    return replace_once(s,'            ControlsCard(\n','''            OutlinedButton(onClick = onOpenMonitor, modifier = Modifier.fillMaxWidth()) {
                Text("Connection Monitor")
            }
            Spacer(modifier = Modifier.height(12.dp))
            ControlsCard(
''')

def gradle(s):
    s=replace_once(s,'versionName = "0.2.0"','versionName = "0.3.0"')
    s=replace_once(s,'versionCode = 9','versionCode = 10')
    return replace_once(s,'implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")','implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")\n    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")')

shutil.copyfile(root/'monitor/ConnectionMonitor.kt',pkg/'ui/screens/ConnectionMonitor.kt')
edit(pkg/'service/ProxyService.kt',service)
edit(pkg/'ui/MainActivity.kt',activity)
edit(pkg/'ui/screens/MainScreen.kt',main_screen)
edit(src/'app/build.gradle.kts',gradle)
with (src/'TELEBRIDGE_CHANGES.md').open('a',encoding='utf-8') as f:
    f.write('\n0.3.0: Added local passive service-state monitor, automatic restart counters, default network events and visible-only dashboard. No added background probes or wake locks. Unfinished intervals across process death are unmeasured.\n')
print('Connection Monitor integration complete.')
