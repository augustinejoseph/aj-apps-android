package com.aj.apps

enum class AppModule(val title: String, val available: Boolean) {
    Journal("Journal", true),
    Notes("Notes", false),
    Health("Health", false),
    Library("Library", false)
}
