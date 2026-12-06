package app.ikeys

import android.content.ClipboardManager
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.ikeys.ui.EnterKind
import app.ikeys.ui.KeyboardView
import app.ikeys.ui.SideKey

class KeyboardService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    private lateinit var settings: SharedPreferences
    private lateinit var history: ClipboardHistory
    private lateinit var clipboard: ClipboardManager
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClip() }

    private var enterKind by mutableStateOf(EnterKind.Newline)

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        settings = getSharedPreferences("settings", MODE_PRIVATE)
        history = ClipboardHistory(this)
        clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.addPrimaryClipChangedListener(clipListener)
    }

    override fun onCreateInputView(): View {
        val decor = window.window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        val initialSideKey =
            if (settings.getString(KEY_SIDE, VALUE_CLIPBOARD) == VALUE_COMMA) SideKey.Comma
            else SideKey.Clipboard

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                KeyboardView(
                    enterKind = enterKind,
                    clipboardItems = history.items,
                    initialSideKey = initialSideKey,
                    onText = ::commitText,
                    onBackspace = ::deleteBackward,
                    onEnter = ::handleEnter,
                    onSideKeyChange = ::saveSideKey,
                    onClearClipboard = history::clear,
                )
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        enterKind = enterKindFor(info)
        captureClip()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(clipListener)
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
    }

    // ---- Ввод ----

    private fun commitText(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun deleteBackward() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) {
            ic.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            ic.commitText("", 1)
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        if (enterKind == EnterKind.Newline) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        } else {
            val action = (currentInputEditorInfo?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
            ic.performEditorAction(action)
        }
    }

    private fun enterKindFor(info: EditorInfo?): EnterKind {
        if (info == null) return EnterKind.Newline
        val multiline = info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
        val noAction = info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (multiline || noAction) return EnterKind.Newline
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> EnterKind.Go
            EditorInfo.IME_ACTION_SEARCH -> EnterKind.Search
            EditorInfo.IME_ACTION_SEND -> EnterKind.Send
            EditorInfo.IME_ACTION_NEXT -> EnterKind.Next
            EditorInfo.IME_ACTION_DONE -> EnterKind.Done
            else -> EnterKind.Newline
        }
    }

    // ---- Настройки и буфер ----

    private fun saveSideKey(key: SideKey) {
        val value = if (key == SideKey.Comma) VALUE_COMMA else VALUE_CLIPBOARD
        settings.edit().putString(KEY_SIDE, value).apply()
    }

    private fun captureClip() {
        runCatching {
            val clip = clipboard.primaryClip ?: return
            if (clip.itemCount == 0) return
            // Не сохраняем фрагменты, которые приложение пометило как конфиденциальные.
            val sensitive = clip.description.extras?.getBoolean(EXTRA_IS_SENSITIVE) == true
            if (sensitive) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString()
            if (!text.isNullOrBlank()) history.add(text)
        }
    }

    private companion object {
        const val KEY_SIDE = "side_key"
        const val VALUE_CLIPBOARD = "clipboard"
        const val VALUE_COMMA = "comma"
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
