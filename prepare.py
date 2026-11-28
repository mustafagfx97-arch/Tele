#!/usr/bin/env python3
from pathlib import Path
import subprocess, sys
ROOT=Path(__file__).resolve().parent
SRC=ROOT/'source'
URL='https://github.com/crim50n/tg-ws-proxy-android.git'
TAG='v1.7.0'
PKG='app/src/main/java/dev/minios/tgwsproxy/'

def run(*args,cwd=None):
    subprocess.run(args,cwd=cwd,check=True)

def patch(path,pairs):
    p=SRC/path
    t=p.read_text(encoding='utf-8')
    for a,b in pairs:
        if t.count(a)!=1: raise RuntimeError(f'{path}: expected one match for {a!r}, got {t.count(a)}')
        t=t.replace(a,b,1)
    p.write_text(t,encoding='utf-8')

def main():
    if SRC.exists(): sys.exit('source already exists; use a fresh folder.')
    run('git','clone','--depth','1','--branch',TAG,URL,str(SRC))
    rev=subprocess.check_output(['git','rev-parse','HEAD'],cwd=SRC,text=True).strip()
    if rev != '41f4d4ff9a5f14c5ffbc5b9a4662099cd11c7738': sys.exit('Unexpected upstream revision.')
    patch('app/build.gradle.kts',[
        ('applicationId = "dev.minios.tgwsproxy"','applicationId = "org.telebridge.eco"\n        resourceConfigurations += listOf("en")'),
        ('versionName = "1.7.0"','versionName = "0.2.0"'),
        ('manifestPlaceholders["appLabel"] = "TG WS Proxy Dev"','manifestPlaceholders["appLabel"] = "TeleBridge Eco"'),
    ])
    patch('app/src/main/res/values/strings.xml',[
        ('name="app_name" translatable="false">TG WS Proxy</string>','name="app_name" translatable="false">TeleBridge Eco</string>'),
        ('name="notification_title" translatable="false">TG WS Proxy</string>','name="notification_title" translatable="false">TeleBridge Eco</string>'),
        ('Starts the proxy automatically after Android finishes booting. Disabled by default.','Starts the proxy automatically after Android finishes booting. Turn this off to prevent boot startup.'),
        ('</resources>','    <string name="telebridge_updates_manual">Install future TeleBridge builds manually. Upstream updates are not installed by this app.</string>\n</resources>'),
    ])
    patch(PKG+'data/ConfigRepository.kt',[
        ('prefs[Keys.POOL_SIZE] ?: 4','prefs[Keys.POOL_SIZE] ?: 2'),
        ('startOnBoot = prefs[Keys.START_ON_BOOT] ?: false','startOnBoot = prefs[Keys.START_ON_BOOT] ?: true'),
        ('showTrafficInNotification = prefs[Keys.SHOW_TRAFFIC_IN_NOTIFICATION] ?: true','showTrafficInNotification = prefs[Keys.SHOW_TRAFFIC_IN_NOTIFICATION] ?: false'),
    ])
    patch(PKG+'ui/MainViewModel.kt',[
        ('        checkForUpdates(manual = false)','        // TeleBridge: no upstream automatic update checks.'),
        ('delay(1000)','delay(15_000)'),
        ('"TG WS Proxy Link"','"TeleBridge Eco Link"'),
    ])
    patch(PKG+'ui/MainActivity.kt',[
        ('onCheckForUpdates = { viewModel.checkForUpdates() },','onCheckForUpdates = { Toast.makeText(context, R.string.telebridge_updates_manual, Toast.LENGTH_LONG).show() },'),
    ])
    patch(PKG+'service/ProxyService.kt',[
        ('TgWsProxyServer.globalVerbose = dev.minios.tgwsproxy.BuildConfig.DEBUG','TgWsProxyServer.globalVerbose = false'),
        ('private fun startUpdateChecks(runtimeId: Long) = synchronized(runtimeOwnershipLock) {','private fun startUpdateChecks(runtimeId: Long) {\n        // TeleBridge builds are updated manually.\n    }\n    @Suppress("unused")\n    private fun upstreamUpdateChecksDisabled(runtimeId: Long) = synchronized(runtimeOwnershipLock) {'),
        ('delay(5_000)\n                updateNotification','delay(15_000)\n                updateNotification'),
    ])
    patch('app/src/main/AndroidManifest.xml',[
        ('    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n',''),
        ('android:icon="@mipmap/ic_launcher"','android:icon="@drawable/telebridge_icon"'),
    ])
    p=SRC/'app/src/main/res/drawable/telebridge_icon.xml'
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text('''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#102539" android:pathData="M0,0H108V108H0Z"/>
    <path android:fillColor="#38BDF8" android:pathData="M18,48L88,22L73,83L51,64L38,77L40,56L18,48Z"/>
    <path android:fillColor="#F1FAFF" android:pathData="M40,56L77,33L51,64L38,77Z"/>
</vector>''',encoding='utf-8')
    (SRC/'TELEBRIDGE_CHANGES.md').write_text(f'TeleBridge Eco 0.2.0\nDerived from {URL} at {rev}. MIT license; retain original LICENSE and attribution. English-only resources, own app ID and icon, boot startup enabled, notification traffic disabled, slower UI refresh, upstream app-update checks disabled, existing upstream battery profile and network engine retained.\n',encoding='utf-8')
    run('git','diff','--stat',cwd=SRC)
    print('Source prepared. Review source/ before building.')
if __name__=='__main__': main()
