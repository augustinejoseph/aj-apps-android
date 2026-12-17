package com.aj.apps

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow

enum class Module(val title: String, val destinations: List<String>, val create: String, val more: List<String>) {
    Journal("Journal", listOf("Journal", "Photos", "Queue", "More"), "New entry", listOf("Calendar", "Trash", "Settings", "Account")),
    Notes("Notes", listOf("Notes", "Expenses", "Loans", "More"), "New note", listOf("Folders", "Trash", "Versions", "Settings", "Account")),
    Health("Health", listOf("Home", "Diet", "Train", "More"), "Log activity", listOf("Weight", "Alcohol", "Analytics", "AI insights", "Settings", "Account")),
    Library("Library", listOf("All books", "Reading now", "Bookmarked", "More"), "Add a book", listOf("To read", "Have read", "Categories", "Processing", "Settings", "Account"))
}
class PreviewModel(private val state: SavedStateHandle) : ViewModel() {
    val module: StateFlow<String> = state.getStateFlow("module", Module.Journal.name)
    fun switch(module: Module) { state["module"] = module.name }
    fun destination(module: Module): StateFlow<Int> = state.getStateFlow("tab.${module.name}", 0)
    fun select(module: Module, tab: Int) { require(tab in module.destinations.indices); state["tab.${module.name}"] = tab }
    fun draft(module: Module): StateFlow<String> = state.getStateFlow("draft.${module.name}", "")
    fun write(module: Module, text: String) { state["draft.${module.name}"] = text.take(4000) }
}
