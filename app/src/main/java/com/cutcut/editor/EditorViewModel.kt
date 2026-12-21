package com.cutcut.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.cutcut.model.CutCutProject
import com.cutcut.timeline.UndoManager

class EditorViewModel(initial: Project, private val store: ProjectStore) : ViewModel() {
    private val history = UndoManager(initial.timeline)
    var project by mutableStateOf(initial)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private fun publish(timeline: CutCutProject) {
        project = Project(timeline, System.currentTimeMillis())
        canUndo = history.canUndo
        canRedo = history.canRedo
    }
    fun edit(action: (CutCutProject) -> CutCutProject) {
        val next = action(history.current)
        if (next == history.current) return
        // Commit to disk first so a failed write cannot silently advance editor history.
        store.save(Project(next, System.currentTimeMillis()))
        history.execute { next }
        publish(next)
    }
    fun undo() {
        if (!history.undo()) return
        try { store.save(Project(history.current, System.currentTimeMillis())) }
        catch (e: Exception) { history.redo(); throw e }
        publish(history.current)
    }
    fun redo() {
        if (!history.redo()) return
        try { store.save(Project(history.current, System.currentTimeMillis())) }
        catch (e: Exception) { history.undo(); throw e }
        publish(history.current)
    }
    class Factory(private val initial: Project, private val store: ProjectStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = EditorViewModel(initial, store) as T
    }
}
