package com.netpulse.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netpulse.app.data.Store
import com.netpulse.app.net.ApInfo
import com.netpulse.app.net.Host
import com.netpulse.app.net.LanInfo
import com.netpulse.app.net.NetUtils
import com.netpulse.app.net.WifiHelper
import com.netpulse.app.net.WifiNow
import com.netpulse.app.update.UpdateNotifier
import com.netpulse.app.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val store = Store(app)
    var tab by mutableIntStateOf(0)

    // ---------- LAN scan ----------
    var hosts by mutableStateOf<List<Host>>(emptyList())
    var scanning by mutableStateOf(false)
    var scanDone by mutableIntStateOf(0)
    var lan by mutableStateOf<LanInfo?>(null)
    var scannedOnce = false
    var names by mutableStateOf(store.names())
    private var scanJob: Job? = null

    fun startScan() {
        if (scanning) return
        scannedOnce = true
        val info = NetUtils.lanInfo(getApplication<Application>())
        lan = info
        hosts = emptyList()
        scanDone = 0
        if (info == null) return
        scanning = true
        scanJob = viewModelScope.launch {
            val found = mutableListOf<Host>()
            try {
                NetUtils.scan(info, { d, _ -> scanDone = d }) { h ->
                    synchronized(found) {
                        found.add(h)
                        hosts = found.sortedBy { it.ip.substringAfterLast('.').toInt() }
                    }
                }
            } finally {
                scanning = false
                store.lastDevices = found.size
            }
        }
    }

    fun rename(ip: String, name: String) {
        store.setName(ip, name)
        names = store.names()
    }

    fun openPorts(ip: String) {
        if (toolRunning) stopTool()
        toolMode = 2
        toolHost = ip
        tab = 2
        runTool()
    }

    // ---------- Speed ----------
    var speedRunning by mutableStateOf(false)
    var stage by mutableIntStateOf(0)
    var curDown by mutableDoubleStateOf(0.0)
    var curUp by mutableDoubleStateOf(0.0)
    var curPing by mutableDoubleStateOf(0.0)
    var curJitter by mutableDoubleStateOf(0.0)
    var curLoss by mutableDoubleStateOf(0.0)
    var curGrade by mutableIntStateOf(-1)
    var speedError by mutableStateOf(false)
    var history by mutableStateOf(store.history())
    private var speedJob: Job? = null

    fun startSpeed() {
        if (speedRunning) return
        speedRunning = true
        speedError = false
        curDown = 0.0
        curUp = 0.0
        curPing = 0.0
        curJitter = 0.0
        curLoss = 0.0
        curGrade = -1
        stage = 1
        speedJob = viewModelScope.launch {
            try {
                val ps = NetUtils.tcpPing()
                curPing = ps.avg
                curJitter = ps.jitter
                curLoss = ps.loss
                stage = 2
                curDown = NetUtils.download { curDown = it }
                delay(900) // để kim dừng ở kết quả Download rồi mới chuyển sang Upload
                stage = 3
                curUp = try {
                    NetUtils.upload { curUp = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    0.0
                }
                curGrade = NetUtils.grade(curDown, curPing, curLoss)
                store.addRecord(
                    Store.Rec(System.currentTimeMillis(), curDown, curUp, curPing, curJitter, curLoss, curGrade),
                )
                history = store.history()
                store.lastSsid = WifiHelper.current(getApplication<Application>())?.ssid
                    ?.takeIf { it.isNotBlank() } ?: store.lastSsid
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                speedError = true
            } finally {
                speedRunning = false
                stage = 0
            }
        }
    }

    fun clearHistory() {
        store.clearHistory()
        history = emptyList()
    }

    // ---------- Tools ----------
    var toolMode by mutableIntStateOf(0)
    var toolHost by mutableStateOf("")
    var toolLines by mutableStateOf<List<String>>(emptyList())
    var portRows by mutableStateOf<List<Triple<Int, String, Boolean>>>(emptyList())
    var toolRunning by mutableStateOf(false)
    private var toolJob: Job? = null

    fun setMode(m: Int) {
        if (toolRunning) stopTool()
        toolMode = m
        toolLines = emptyList()
        portRows = emptyList()
    }

    fun stopTool() {
        toolJob?.cancel()
    }

    private fun addLine(s: String) {
        synchronized(this) { toolLines = toolLines + s }
    }

    fun runTool() {
        val host = toolHost.trim()
        if (host.isEmpty() || toolRunning) return
        toolLines = emptyList()
        portRows = emptyList()
        toolRunning = true
        val mode = toolMode
        toolJob = viewModelScope.launch {
            try {
                when (mode) {
                    0 -> NetUtils.ping(host, 4) { addLine(it) }
                    1 -> NetUtils.trace(host) { addLine(it) }
                    2 -> NetUtils.portScan(host) { p, n, open ->
                        synchronized(this@AppViewModel) {
                            portRows = (portRows + Triple(p, n, open)).sortedBy { it.first }
                        }
                    }
                    else -> NetUtils.dns(host).forEach { addLine(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                addLine("Error: ${e.message}")
            } finally {
                toolRunning = false
            }
        }
    }

    // ---------- Wi-Fi ----------
    var wifi by mutableStateOf<WifiNow?>(null)
    var aps by mutableStateOf<List<ApInfo>>(emptyList())
    var apScanning by mutableStateOf(false)
    var pubIp by mutableStateOf("")
    var pubIsp by mutableStateOf("")
    var band5 by mutableStateOf(false)

    fun refreshWifi() {
        val ctx = getApplication<Application>()
        wifi = WifiHelper.current(ctx)
        wifi?.ssid?.takeIf { it.isNotBlank() }?.let { store.lastSsid = it }
        viewModelScope.launch {
            try {
                val r = NetUtils.publicIp()
                pubIp = r.first
                pubIsp = r.second
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pubIp = ""
                pubIsp = ""
            }
        }
    }

    fun scanAps() {
        if (apScanning) return
        apScanning = true
        viewModelScope.launch {
            try {
                aps = WifiHelper.scan(getApplication<Application>())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                apScanning = false
            }
        }
    }

    // ---------- Cập nhật OTA ----------
    var update by mutableStateOf<Updater.Info?>(null)
    var updateDialog by mutableStateOf(false)
    var updateChecking by mutableStateOf(false)
    var updateMsg by mutableStateOf<Int?>(null)
    var updateProgress by mutableFloatStateOf(-1f) // -1 = không tải
    var updateError by mutableStateOf<String?>(null)
    private var lastCheck = 0L
    private var dlJob: Job? = null

    /** manual: người dùng bấm kiểm tra; showDialog: hiện hộp thoại nếu có bản mới. */
    fun checkUpdate(manual: Boolean, showDialog: Boolean) {
        if (updateChecking) return
        updateChecking = true
        updateMsg = null
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val info = Updater.fetchLatest()
                lastCheck = SystemClock.elapsedRealtime()
                if (info != null && Updater.isNewer(info.tag, Updater.installedVersion(ctx))) {
                    update = info
                    if (manual || showDialog) updateDialog = true
                    else UpdateNotifier.notifyOnce(ctx, info)
                } else {
                    update = null
                    if (manual) updateMsg = R.string.update_latest
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (manual) updateMsg = R.string.update_check_failed
            } finally {
                updateChecking = false
            }
        }
    }

    /** Quay lại app sau >= 3 giờ: kiểm tra lại, chỉ hiện thẻ + thông báo, không bật hộp thoại. */
    fun recheckIfStale() {
        if (lastCheck != 0L && SystemClock.elapsedRealtime() - lastCheck < Updater.RECHECK_MS) return
        checkUpdate(manual = false, showDialog = false)
    }

    fun startUpdate() {
        val info = update ?: return
        if (updateProgress >= 0f) return
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) {
            updateError = ctx.getString(R.string.update_allow_install)
            Updater.openInstallSettings(ctx)
            return
        }
        updateError = null
        updateProgress = 0f
        dlJob = viewModelScope.launch {
            try {
                val f = Updater.download(ctx, info) { updateProgress = it }
                updateProgress = -1f
                updateDialog = false
                Updater.install(ctx, f)
            } catch (e: CancellationException) {
                updateProgress = -1f
                throw e
            } catch (_: Exception) {
                updateProgress = -1f
                updateError = ctx.getString(R.string.update_download_failed)
            }
        }
    }

    fun dismissUpdate() {
        dlJob?.cancel()
        updateProgress = -1f
        updateDialog = false
        updateError = null
    }
}
