package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.lang.ref.WeakReference

private const val TAG = "DivulgeAccessibility"

class DivulgeAccessibilityService : AccessibilityService() {

    private var lastEditableNode: AccessibilityNodeInfo? = null
    private var lastEditablePackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        Log.d(TAG, "Divulge auto-paste accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        // Ignore our own app's overlay/notifications so we retain the target app's textbox.
        if (pkg == packageName) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val source = event.source
                if (source != null && source.isEditable && source.isFocused) {
                    lastEditableNode = source
                    lastEditablePackage = pkg
                    return
                }
                val activeFocus = try {
                    rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                } catch (_: Exception) {
                    null
                }
                if (activeFocus != null && activeFocus.isEditable) {
                    lastEditableNode = activeFocus
                    lastEditablePackage = pkg
                }
            }
        }
    }

    override fun onInterrupt() {
        // No continuous feedback held.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instanceRef = null
        lastEditableNode = null
        lastEditablePackage = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        instanceRef = null
        lastEditableNode = null
        lastEditablePackage = null
    }

    private fun findBestEditableTarget(): AccessibilityNodeInfo? {
        val currentRoot = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }

        val rootFocused = currentRoot?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (rootFocused != null && rootFocused.isEditable && rootFocused.isEnabled) {
            return rootFocused
        }

        val cached = lastEditableNode
        if (cached != null) {
            val refreshed = try {
                cached.refresh()
            } catch (_: Exception) {
                false
            }
            if (refreshed && cached.isEditable && cached.isEnabled &&
                (currentRoot == null || cached.packageName?.toString() == currentRoot.packageName?.toString() ||
                    cached.packageName?.toString() == lastEditablePackage)
            ) {
                return cached
            }
        }

        // Last resort: breadth-first search for a focused editable field in the active window.
        if (currentRoot != null) {
            return findFirstFocusedEditable(currentRoot)
        }
        return null
    }

    private fun findFirstFocusedEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++
            if (node.isEditable && node.isEnabled && node.isFocused) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun insertIntoNode(node: AccessibilityNodeInfo, textToInsert: String): Boolean {
        if (!node.isEditable || !node.isEnabled) return false

        val isShowingHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.isShowingHintText
        } else {
            false
        }

        val existingText = if (isShowingHint) "" else node.text?.toString().orEmpty()
        val selStart = node.textSelectionStart
        val selEnd = node.textSelectionEnd

        val updatedText: String
        val cursorTarget: Int
        if (selStart in 0..existingText.length && selEnd in 0..existingText.length) {
            val start = minOf(selStart, selEnd)
            val end = maxOf(selStart, selEnd)
            val prefix = existingText.substring(0, start)
            val suffix = existingText.substring(end)
            val needsSpaceBefore = prefix.isNotEmpty() && !prefix.last().isWhitespace()
            val needsSpaceAfter = suffix.isNotEmpty() && !suffix.first().isWhitespace()
            val middle = buildString {
                if (needsSpaceBefore) append(' ')
                append(textToInsert)
                if (needsSpaceAfter) append(' ')
            }
            updatedText = prefix + middle + suffix
            cursorTarget = (prefix + middle).length
        } else {
            val needsSpaceBefore = existingText.isNotEmpty() && !existingText.last().isWhitespace()
            updatedText = if (needsSpaceBefore) {
                "$existingText $textToInsert"
            } else {
                "$existingText$textToInsert"
            }
            cursorTarget = updatedText.length
        }

        // Strategy A: ACTION_SET_TEXT (reliable across native EditText & most Compose/modern apps)
        val setArgs = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                updatedText
            )
        }
        val setOk = try {
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_SET_TEXT failed", e)
            false
        }

        if (setOk) {
            try {
                val selArgs = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursorTarget)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursorTarget)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
            } catch (_: Exception) { }
            return true
        }

        // Strategy B: ACTION_PASTE from clipboard (works on WebViews & custom rich-text inputs)
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_PASTE fallback failed", e)
            false
        }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<DivulgeAccessibilityService>? = null

        fun isConnected(): Boolean = instanceRef?.get() != null

        /**
         * Always copies text to the clipboard first, then attempts to paste directly into the
         * currently focused textbox of the active app. Returns true if direct insertion succeeded.
         */
        fun copyAndInsertText(context: Context, text: String): Boolean {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Divulge dictation", text))

            val service = instanceRef?.get() ?: return false
            val target = service.findBestEditableTarget() ?: return false
            return service.insertIntoNode(target, text)
        }
    }
}
