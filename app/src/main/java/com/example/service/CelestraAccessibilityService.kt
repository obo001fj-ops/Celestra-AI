package com.example.service

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.Locale

data class AccessibilityScreenSnapshot(
    val isServiceConnected: Boolean = false,
    val activePackageName: String = "",
    val visibleTexts: List<String> = emptyList(),
    val isSensitiveProtectedScreen: Boolean = false,
    val sensitiveReason: String = "",
    val updatedAtMs: Long = 0L
)

/**
 * User-enabled Accessibility Service backing CELESTRA Universal Device Agent 1.0.
 * Strictly blocks reading text from or typing into password, banking, PIN, OTP, or security screens.
 */
class CelestraAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        refreshSnapshot()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        refreshSnapshot()
    }

    override fun onInterrupt() {
        _snapshot.value = _snapshot.value.copy(isServiceConnected = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        _snapshot.value = AccessibilityScreenSnapshot(isServiceConnected = false)
    }

    fun refreshSnapshot(): AccessibilityScreenSnapshot {
        val root = runCatching { rootInActiveWindow }.getOrNull()
        val pkg = root?.packageName?.toString().orEmpty()
        if (root == null) {
            val emptySnap = AccessibilityScreenSnapshot(
                isServiceConnected = true,
                activePackageName = pkg,
                updatedAtMs = System.currentTimeMillis()
            )
            _snapshot.value = emptySnap
            return emptySnap
        }

        val sensitiveCheck = detectSensitiveScreen(pkg, root)
        if (sensitiveCheck != null) {
            // Privacy rule: do NOT extract or store visible text on sensitive/password/banking screens
            val protectedSnap = AccessibilityScreenSnapshot(
                isServiceConnected = true,
                activePackageName = pkg,
                visibleTexts = emptyList(),
                isSensitiveProtectedScreen = true,
                sensitiveReason = sensitiveCheck,
                updatedAtMs = System.currentTimeMillis()
            )
            _snapshot.value = protectedSnap
            return protectedSnap
        }

        val labels = mutableListOf<String>()
        collectVisibleTexts(root, labels, maxItems = 40)
        val snap = AccessibilityScreenSnapshot(
            isServiceConnected = true,
            activePackageName = pkg,
            visibleTexts = labels.distinct(),
            isSensitiveProtectedScreen = false,
            updatedAtMs = System.currentTimeMillis()
        )
        _snapshot.value = snap
        return snap
    }

    companion object {
        private var instanceRef: WeakReference<CelestraAccessibilityService>? = null
        private val _snapshot = MutableStateFlow(AccessibilityScreenSnapshot())
        val snapshot: StateFlow<AccessibilityScreenSnapshot> = _snapshot.asStateFlow()

        private val SENSITIVE_PACKAGE_KEYWORDS = listOf(
            "bank", "wallet", "paypal", "opay", "palmpay", "kuda", "moniepoint",
            "gtbank", "zenith", "accessbank", "uba", "firstbank", "fidelity",
            "authenticator", "keychain", "1password", "bitwarden", "lastpass",
            "vending", "walletapp", "credential"
        )

        private val SENSITIVE_FIELD_KEYWORDS = listOf(
            "password", "passcode", "pin code", "enter pin", "otp", "cvv",
            "card number", "one-time password", "biometric", "secret phrase", "seed phrase"
        )

        fun isServiceEnabled(): Boolean = instanceRef?.get() != null

        fun currentSnapshot(): AccessibilityScreenSnapshot =
            instanceRef?.get()?.refreshSnapshot() ?: _snapshot.value

        fun performClickByText(targetLabel: String): Pair<Boolean, String> {
            val service = instanceRef?.get()
                ?: return false to "Accessibility permission is not enabled yet. Enable CELESTRA Device Assistant in Android Accessibility Settings."
            val snap = service.refreshSnapshot()
            if (snap.isSensitiveProtectedScreen) {
                return false to "Blocked on sensitive screen (${snap.sensitiveReason}) for your security."
            }
            val root = service.rootInActiveWindow ?: return false to "Active window unavailable."
            val nodes = root.findAccessibilityNodeInfosByText(targetLabel)
            for (node in nodes.orEmpty()) {
                var cur: AccessibilityNodeInfo? = node
                while (cur != null) {
                    if (cur.isClickable) {
                        val ok = cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        return ok to if (ok) "Tapped '$targetLabel'." else "Could not click '$targetLabel'."
                    }
                    cur = cur.parent
                }
            }
            return false to "No interactive element matching '$targetLabel' is currently visible."
        }

        fun performScroll(forward: Boolean): Pair<Boolean, String> {
            val service = instanceRef?.get()
                ?: return false to "Accessibility permission is not enabled yet."
            val snap = service.refreshSnapshot()
            if (snap.isSensitiveProtectedScreen) {
                return false to "Blocked on sensitive screen (${snap.sensitiveReason})."
            }
            val root = service.rootInActiveWindow ?: return false to "Active window unavailable."
            val scrollable = findFirstScrollable(root)
                ?: return false to "No scrollable view found on current screen."
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            val ok = scrollable.performAction(action)
            return ok to if (ok) (if (forward) "Scrolled forward." else "Scrolled backward.") else "Reached scroll boundary."
        }

        fun performTextInput(text: String): Pair<Boolean, String> {
            val service = instanceRef?.get()
                ?: return false to "Accessibility permission is not enabled yet."
            val snap = service.refreshSnapshot()
            if (snap.isSensitiveProtectedScreen) {
                return false to "Security policy blocks typing into sensitive/password fields (${snap.sensitiveReason})."
            }
            val root = service.rootInActiveWindow ?: return false to "Active window unavailable."
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditable(root)
                ?: return false to "No editable text field focused on screen."
            if (focused.isPassword) {
                return false to "Security policy refuses to type into password fields."
            }
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            return ok to if (ok) "Entered text into active field." else "Target app rejected text insertion."
        }

        fun performGlobalBack(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_BACK) == true

        fun performGlobalHome(): Boolean =
            instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_HOME) == true

        fun detectSensitiveScreen(packageName: String, root: AccessibilityNodeInfo): String? {
            val lowPkg = packageName.lowercase(Locale.US)
            SENSITIVE_PACKAGE_KEYWORDS.firstOrNull { lowPkg.contains(it) }?.let {
                return "Protected financial/credential app ($it)"
            }
            return scanNodeForSensitiveInput(root, depth = 0)
        }

        private fun scanNodeForSensitiveInput(node: AccessibilityNodeInfo?, depth: Int): String? {
            if (node == null || depth > 10) return null
            if (node.isPassword) return "Password input field active"
            val label = "${node.text ?: ""} ${node.contentDescription ?: ""} ${node.hintText ?: ""}".lowercase(Locale.US)
            SENSITIVE_FIELD_KEYWORDS.firstOrNull { label.contains(it) }?.let {
                return "Sensitive field ($it)"
            }
            for (i in 0 until node.childCount) {
                scanNodeForSensitiveInput(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }

        private fun collectVisibleTexts(node: AccessibilityNodeInfo?, out: MutableList<String>, maxItems: Int, depth: Int = 0) {
            if (node == null || out.size >= maxItems || depth > 12) return
            if (!node.isPassword) {
                val txt = node.text?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 160 }
                    ?: node.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 160 }
                if (txt != null) out.add(txt)
            }
            for (i in 0 until node.childCount) {
                if (out.size >= maxItems) break
                collectVisibleTexts(node.getChild(i), out, maxItems, depth + 1)
            }
        }

        private fun findFirstScrollable(node: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
            if (node == null || depth > 12) return null
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                findFirstScrollable(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }

        private fun findFirstEditable(node: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
            if (node == null || depth > 12) return null
            if (node.isEditable && !node.isPassword) return node
            for (i in 0 until node.childCount) {
                findFirstEditable(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }
    }
}
