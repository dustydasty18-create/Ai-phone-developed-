package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class PhoneAgentService : AccessibilityService() {

    companion object {
        private const val TAG = "PhoneAgentService"
        private const val MAX_ELEMENTS = 100
        private const val MAX_SCREENSHOT_WIDTH = 720

        @Volatile
        var instance: PhoneAgentService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        private val RISKY_KEYWORDS = listOf(
            "pay ", "pay now", "purchase", "buy now", "checkout", "place order",
            "transfer", "send money", "wire ", "delete account", "factory reset",
            "erase all", "uninstall", "confirm payment", "authorize payment"
        )

        fun isRiskyLabel(label: String): Boolean {
            val normalized = " ${label.lowercase()} "
            return RISKY_KEYWORDS.any { normalized.contains(it) }
        }
    }

    private var lastElements: List<UiElement> = emptyList()
    private val overlayController by lazy { OverlayBubbleController(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "PhoneAgent AccessibilityService connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            _activePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "PhoneAgent AccessibilityService interrupted.")
    }

    override fun onDestroy() {
        overlayController.hide()
        instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    fun showOverlay(statusText: String, onStop: () -> Unit) {
        if (Settings.canDrawOverlays(this)) {
            overlayController.show(statusText, onStop)
        }
    }

    fun updateOverlay(statusText: String) {
        overlayController.updateStatus(statusText)
    }

    fun hideOverlay() {
        overlayController.hide()
    }

    fun getScreenSize(): Pair<Int, Int> {
        val metrics = resources.displayMetrics
        return Pair(metrics.widthPixels, metrics.heightPixels)
    }

    fun getInstalledAppsSummary(): String {
        return try {
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = packageManager.queryIntentActivities(intent, 0)
            apps.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val name = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                if (name.isBlank()) null else "$name ($pkg)"
            }.distinct().take(80).joinToString(", ")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query installed apps", e)
            ""
        }
    }

    fun getElementById(id: Int): UiElement? = lastElements.find { it.id == id }

    fun scanScreenElements(): String {
        val root = rootInActiveWindow ?: return "Screen root unavailable (locked or transitioning)."
        val collected = mutableListOf<UiElement>()
        traverseNode(root, collected)
        lastElements = collected

        if (collected.isEmpty()) {
            return "No accessible UI elements found on this screen. Rely on screenshot."
        }

        val currentPkg = root.packageName?.toString().orEmpty()
        return buildString {
            if (currentPkg.isNotBlank()) {
                appendLine("ACTIVE APP: $currentPkg")
            }
            collected.forEach { el ->
                val flags = buildList {
                    if (el.isClickable) add("clickable")
                    if (el.isEditable) add("editable")
                    if (el.isScrollable) add("scrollable")
                }.joinToString(",")
                val idSuffix = if (el.viewId.isNotBlank()) " id=${el.viewId}" else ""
                appendLine(
                    "[${el.id}] \"${el.label}\" (${el.className}$idSuffix) [$flags] at (${el.centerX}, ${el.centerY})"
                )
            }
        }
    }

    private fun traverseNode(node: AccessibilityNodeInfo, out: MutableList<UiElement>) {
        if (out.size >= MAX_ELEMENTS) return
        val rect = Rect()
        node.getBoundsInScreen(rect)

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else {
            ""
        }
        val label = text.ifEmpty { desc }.ifEmpty { hint }
        val viewId = node.viewIdResourceName?.substringAfterLast("/")?.take(28).orEmpty()

        val useful = (node.isClickable || node.isEditable || node.isScrollable || label.isNotEmpty()) &&
            rect.width() > 0 && rect.height() > 0 && node.isVisibleToUser

        if (useful) {
            out.add(
                UiElement(
                    id = out.size,
                    label = label.replace("\n", " ").take(64),
                    className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                    viewId = viewId,
                    bounds = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY(),
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    node = node
                )
            )
        }

        for (i in 0 until node.childCount) {
            if (out.size >= MAX_ELEMENTS) break
            val child = node.getChild(i) ?: continue
            traverseNode(child, out)
        }
    }

    suspend fun takeScaledScreenshot(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null
        }
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            try {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(
                                    screenshot.hardwareBuffer,
                                    screenshot.colorSpace
                                )
                                screenshot.hardwareBuffer.close()
                                if (hwBitmap == null) {
                                    if (cont.isActive) cont.resume(null)
                                    return
                                }
                                val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                hwBitmap.recycle()

                                val scaled = if (swBitmap.width > MAX_SCREENSHOT_WIDTH) {
                                    val ratio = MAX_SCREENSHOT_WIDTH.toFloat() / swBitmap.width
                                    val targetHeight = (swBitmap.height * ratio).toInt().coerceAtLeast(1)
                                    Bitmap.createScaledBitmap(swBitmap, MAX_SCREENSHOT_WIDTH, targetHeight, true)
                                        .also { swBitmap.recycle() }
                                } else {
                                    swBitmap
                                }
                                if (cont.isActive) cont.resume(scaled)
                            } catch (e: Exception) {
                                Log.e(TAG, "Screenshot conversion failed", e)
                                if (cont.isActive) cont.resume(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot failed with error code $errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "takeScreenshot threw exception", e)
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    suspend fun tapElement(id: Int): Boolean {
        val el = lastElements.find { it.id == id } ?: return false
        val directClick = try {
            el.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            false
        }
        if (directClick) return true
        return tapCoordinates(el.centerX.toFloat(), el.centerY.toFloat())
    }

    suspend fun tapCoordinates(x: Float, y: Float): Boolean =
        dispatchPointGesture(x, y, durationMs = 75L)

    suspend fun longPress(x: Float, y: Float): Boolean =
        dispatchPointGesture(x, y, durationMs = 650L)

    private suspend fun dispatchPointGesture(x: Float, y: Float, durationMs: Long): Boolean {
        val (w, h) = getScreenSize()
        val safeX = x.coerceIn(1f, (w - 1).coerceAtLeast(1).toFloat())
        val safeY = y.coerceIn(1f, (h - 1).coerceAtLeast(1).toFloat())

        return suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(safeX, safeY) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                .build()

            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)

            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    suspend fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 350L
    ): Boolean {
        val (w, h) = getScreenSize()
        val maxW = (w - 1).coerceAtLeast(1).toFloat()
        val maxH = (h - 1).coerceAtLeast(1).toFloat()

        return suspendCancellableCoroutine { cont ->
            val path = Path().apply {
                moveTo(x1.coerceIn(1f, maxW), y1.coerceIn(1f, maxH))
                lineTo(x2.coerceIn(1f, maxW), y2.coerceIn(1f, maxH))
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(120L, 1200L)))
                .build()

            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)

            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    fun typeText(elementId: Int?, text: String): Boolean {
        val targetNode = if (elementId != null && elementId >= 0) {
            lastElements.find { it.id == elementId }?.node
        } else {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: lastElements.firstOrNull { it.isEditable }?.node
        } ?: return false

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setResult = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setResult) return true

        // Fallback: clipboard paste for WebViews / custom inputs
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("PhoneAgent", text))
            targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            Log.e(TAG, "Clipboard fallback failed", e)
            false
        }
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    suspend fun scrollDown(): Boolean {
        val (w, h) = getScreenSize()
        return swipe(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.25f, durationMs = 380L)
    }

    suspend fun scrollUp(): Boolean {
        val (w, h) = getScreenSize()
        return swipe(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.78f, durationMs = 380L)
    }

    fun pressEnter(elementId: Int? = null): Boolean {
        val targetNode = if (elementId != null && elementId >= 0) {
            lastElements.find { it.id == elementId }?.node
        } else {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: lastElements.firstOrNull { it.isEditable }?.node
        }
        if (targetNode != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ok = targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            if (ok) return true
        }
        return false
    }

    fun copyToClipboard(text: String): Boolean {
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("PhoneAgent", text))
            true
        } catch (e: Exception) {
            Log.e(TAG, "copyToClipboard failed", e)
            false
        }
    }

    fun pasteFromClipboard(elementId: Int? = null): Boolean {
        val targetNode = if (elementId != null && elementId >= 0) {
            lastElements.find { it.id == elementId }?.node
        } else {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: lastElements.firstOrNull { it.isEditable }?.node
        } ?: return false
        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    fun shareText(text: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Send PhoneAgent output").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e(TAG, "shareText failed", e)
            false
        }
    }

    fun launchApp(packageName: String): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName.trim()) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "launchApp failed for $packageName", e)
            false
        }
    }

    fun openUrl(rawUrl: String): Boolean {
        return try {
            val cleaned = rawUrl.trim()
            val uri = Uri.parse(
                if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) cleaned
                else "https://$cleaned"
            )
            if (uri.scheme != "https" && uri.scheme != "http") return false
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "openUrl failed for $rawUrl", e)
            false
        }
    }

    fun openSystemSettings(settingKey: String): Boolean {
        val action = when (settingKey.lowercase().trim()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "alarm" -> AlarmClock.ACTION_SHOW_ALARMS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "openSystemSettings failed for $settingKey", e)
            false
        }
    }
}
