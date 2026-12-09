package com.droiddeck.launcher.frontend

data class RomScope(val game: String?, val system: String?) {
    val keys: List<String> get() = listOfNotNull(game, system)

    companion object {
        const val ROMS = "/root/ROMs/"
        private val KEY = Regex("(rom|system):.{1,512}")
        fun valid(key: String) = KEY.matches(key)

        fun of(program: String?, args: List<String>): RomScope? {
            val path = (args.lastOrNull { it.startsWith(ROMS) } ?: args.lastOrNull { it.startsWith("/root/") })?.let(RomArchive::withoutMember)
            val emulatorSystem = Library.systemOfProgram(program)
            if (path == null || (!path.startsWith(ROMS) && emulatorSystem == null)) return null
            return forGame(path, emulatorSystem)
        }

        fun running(): List<String> = com.droiddeck.launcher.session.SessionState.let {
            if (it.mode == com.droiddeck.launcher.session.SessionService.MODE_RUN) of(it.program, it.programArgs)?.keys.orEmpty() else emptyList()
        }

        fun forGame(guestPath: String, emulatorSystem: String? = null): RomScope {
            val inside = guestPath.startsWith(ROMS)
            val path = if (inside) guestPath.removePrefix(ROMS) else guestPath
            val folder = if (inside && '/' in path) path.substringBefore('/') else null
            return RomScope(key("rom:", path), key("system:", folder?.let(Library::systemKey) ?: emulatorSystem.orEmpty()))
        }

        fun system(folder: String): String? = key("system:", Library.systemKey(folder))

        private fun key(prefix: String, name: String) = (prefix + name).takeIf(::valid)
    }
}
