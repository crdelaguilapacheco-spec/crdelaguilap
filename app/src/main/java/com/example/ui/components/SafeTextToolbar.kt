package com.example.ui.components

import android.graphics.Rect as AndroidRect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import kotlin.math.roundToInt

private const val MENU_ITEM_COPY = 0
private const val MENU_ITEM_PASTE = 1
private const val MENU_ITEM_CUT = 2
private const val MENU_ITEM_SELECT_ALL = 3

@Composable
fun rememberSafeTextToolbar(): TextToolbar {
    val view = LocalView.current
    val toolbar = remember(view) { SafeTextToolbar(view) }
    DisposableEffect(toolbar) {
        onDispose {
            toolbar.hide()
        }
    }
    return toolbar
}

internal class SafeTextToolbar(
    private val view: View
) : TextToolbar {

    private var actionMode: ActionMode? = null
    private var actionModeAlive: Boolean = false
    private var currentRect: Rect = Rect.Zero
    private var onCopyRequested: (() -> Unit)? = null
    private var onPasteRequested: (() -> Unit)? = null
    private var onCutRequested: (() -> Unit)? = null
    private var onSelectAllRequested: (() -> Unit)? = null

    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        this.currentRect = rect
        this.onCopyRequested = onCopyRequested
        this.onPasteRequested = onPasteRequested
        this.onCutRequested = onCutRequested
        this.onSelectAllRequested = onSelectAllRequested

        if (!view.isAttachedToWindow) {
            actionMode = null
            actionModeAlive = false
            status = TextToolbarStatus.Hidden
            return
        }

        val existing = actionMode
        if (existing != null && actionModeAlive) {
            runCatching {
                existing.invalidate()
                existing.invalidateContentRect()
            }.onFailure {
                actionMode = null
                actionModeAlive = false
                status = TextToolbarStatus.Hidden
            }
            if (actionModeAlive) {
                status = TextToolbarStatus.Shown
                return
            }
        }

        val callback = FloatingToolbarCallback()
        val started = runCatching {
            view.startActionMode(callback, ActionMode.TYPE_FLOATING)
        }.getOrNull()

        if (started != null) {
            actionMode = started
            actionModeAlive = true
            status = TextToolbarStatus.Shown
        } else {
            actionMode = null
            actionModeAlive = false
            status = TextToolbarStatus.Hidden
        }
    }

    override fun hide() {
        val mode = actionMode
        val wasAlive = actionModeAlive
        actionMode = null
        actionModeAlive = false
        status = TextToolbarStatus.Hidden

        if (mode != null && wasAlive && view.isAttachedToWindow) {
            runCatching { mode.finish() }
        }
    }

    internal fun createCallbackForTest(): ActionMode.Callback2 = FloatingToolbarCallback()

    private inner class FloatingToolbarCallback : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            if (mode == null || menu == null) return false
            populateMenu(menu)
            return menu.size() > 0
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            if (mode == null || menu == null) return false
            menu.clear()
            populateMenu(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
            when (item?.itemId) {
                MENU_ITEM_COPY -> onCopyRequested?.invoke()
                MENU_ITEM_PASTE -> onPasteRequested?.invoke()
                MENU_ITEM_CUT -> onCutRequested?.invoke()
                MENU_ITEM_SELECT_ALL -> onSelectAllRequested?.invoke()
                else -> return false
            }
            if (actionMode === mode) {
                hide()
            }
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode?) {
            if (actionMode === mode || mode == null) {
                actionMode = null
                actionModeAlive = false
                status = TextToolbarStatus.Hidden
            }
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: AndroidRect?) {
            outRect?.set(
                currentRect.left.roundToInt(),
                currentRect.top.roundToInt(),
                currentRect.right.roundToInt(),
                currentRect.bottom.roundToInt()
            )
        }

        private fun populateMenu(menu: Menu) {
            onCopyRequested?.let {
                menu.add(Menu.NONE, MENU_ITEM_COPY, 0, android.R.string.copy)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            }
            onPasteRequested?.let {
                menu.add(Menu.NONE, MENU_ITEM_PASTE, 1, android.R.string.paste)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            }
            onCutRequested?.let {
                menu.add(Menu.NONE, MENU_ITEM_CUT, 2, android.R.string.cut)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            }
            onSelectAllRequested?.let {
                menu.add(Menu.NONE, MENU_ITEM_SELECT_ALL, 3, android.R.string.selectAll)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            }
        }
    }
}
