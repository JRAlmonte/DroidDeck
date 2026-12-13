package com.droiddeck.launcher.frontend

import android.content.Context
import android.graphics.Rect
import com.droiddeck.launcher.input.InputAction
import com.droiddeck.launcher.input.InputButtonImages
import com.droiddeck.launcher.input.InputControl
import com.droiddeck.launcher.input.InputElementKind
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputLibrary
import com.droiddeck.launcher.input.InputProfile
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputSurfaceElement
import com.droiddeck.launcher.input.OnScreenLayout
import com.droiddeck.launcher.session.SessionDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsolePresetsTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("input-profiles", Context.MODE_PRIVATE)
    private val pictures get() = File(app.filesDir, InputButtonImages.DIR)
    private val shipped: InputLibrary by lazy {
        InputLibraries.decode(app.assets.open("console-presets/presets.json").bufferedReader().use { it.readText() })!!
    }
    private val presets get() = shipped.profiles.filter { it.id.startsWith("console.") }

    @Before fun reset() {
        for (name in listOf("input-profiles", "input-surfaces", "controller")) app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        pictures.deleteRecursively()
        ConsolePresets.forget()
    }

    private fun restart() = ConsolePresets.forget()

    private fun systems(library: InputLibrary) = library.games.mapValues { it.value.profile }

    private fun newRevision() {
        prefs.edit().putString("consolePresets", "an earlier app").commit()
        restart()
    }

    @Test fun aFailedInstallIsTriedAgainAndGivenUpAfterThreeTries() {
        var tries = 0
        val broken = object : android.content.ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getAssets(): android.content.res.AssetManager { tries++; throw java.io.IOException("no assets") }
        }
        ConsolePresets.ensure(broken)
        assertFalse(ConsolePresets.ready)
        ConsolePresets.ensure(app)
        assertTrue(ConsolePresets.ready)
        assertEquals(29, InputLibraries.read(app).profiles.count { it.id.startsWith("console.") })

        restart()
        tries = 0
        repeat(5) { ConsolePresets.ensure(broken) }
        assertEquals(3, tries)
        assertTrue(ConsolePresets.ready)
    }

    @Test fun onlyConsolesWithGamesGetTheirPresetsAndALaterConsoleGetsItsOwnThen() {
        ConsolePresets.ensure(app, listOf("system:gb"))
        var library = InputLibraries.read(app)
        assertEquals(listOf("game", "desktop", "console.gameboy"), library.profiles.map { it.id })
        assertEquals(mapOf("system:gb" to "console.gameboy"), systems(library))
        assertTrue(ConsolePresets.ready(listOf("system:gb")))
        assertFalse(ConsolePresets.ready(listOf("system:gb", "system:ps2")))
        assertFalse(ConsolePresets.ready)

        restart()
        ConsolePresets.ensure(app, listOf("system:gb", "system:gbc", "system:ps2", "system:unknown"))
        library = InputLibraries.read(app)
        assertEquals(setOf("game", "desktop", "console.gameboy", "console.playstation2"), library.profiles.map { it.id }.toSet())
        assertEquals(mapOf("system:gb" to "console.gameboy", "system:gbc" to "console.gameboy", "system:ps2" to "console.playstation2"), systems(library))
    }

    @Test fun aPresetTheUserRemovedStaysAwayWhenAnotherConsoleOfItGetsGames() {
        ConsolePresets.ensure(app, listOf("system:gb"))
        InputLibraries.update(app) { it.resetGame("system:gb").removeProfile("console.gameboy") }
        restart()

        ConsolePresets.ensure(app, listOf("system:gb", "system:gbc"))

        val library = InputLibraries.read(app)
        assertEquals(listOf("game", "desktop"), library.profiles.map { it.id })
        assertTrue(library.games.isEmpty())
    }

    @Test fun aNewInstallGetsEveryPresetAndEachConsolePicksItsOwn() {
        val before = InputLibraries.read(app)
        assertEquals(listOf("game", "desktop"), before.profiles.map { it.id })

        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)

        assertEquals(29, presets.size)
        assertEquals(listOf("game", "desktop") + presets.map { it.id }, library.profiles.map { it.id })
        assertEquals(before.layouts, library.layouts.take(before.layouts.size))
        assertEquals(before.bindings, library.bindings.take(before.bindings.size))
        assertEquals(systems(shipped), systems(library))
        val game = library.profile(InputProfile.GAME)
        for (preset in presets) {
            val added = library.profile(preset.id)
            assertEquals(game.parts.getValue(InputRole.PHYSICAL), added.parts.getValue(InputRole.PHYSICAL))
            assertEquals(game.parts.getValue(InputRole.SECONDARY), added.parts.getValue(InputRole.SECONDARY))
            assertEquals(shipped.layout(preset.id, InputRole.PRIMARY), library.layout(preset.id, InputRole.PRIMARY))
            assertEquals(shipped.preset(preset.binding(InputRole.PRIMARY)), library.preset(added.binding(InputRole.PRIMARY)))
        }
        assertEquals("console.playstation2", library.activeId(false, library.governing(listOf("rom:ps2/Tekken Tag.iso", "system:ps2"))))
        assertEquals("console.gameboy", library.activeId(false, library.governing(listOf("system:gbc"))))
        assertEquals("console.3ds", library.activeId(false, library.governing(listOf("system:3ds"))))
        assertEquals("console.nintendopad", library.activeId(false, library.governing(listOf("system:switch"))))
        for ((folder, preset) in listOf("arcade" to "arcade", "neogeomvs" to "neogeo", "atari2600" to "atari2600",
                "atari5200" to "atari5200", "atari7800" to "atari7800", "jaguar" to "jaguar", "saturn" to "saturn",
                "sega32x" to "genesis", "lynx" to "lynx", "msx" to "msx")) {
            assertEquals(folder, "console.$preset", library.activeId(false, library.governing(listOfNotNull(RomScope.system(folder)))))
        }
        assertEquals(InputProfile.GAME, library.activeId(false))
        assertEquals(library, InputLibraries.decode(prefs.getString("library", null)!!))
    }

    @Test fun everyConsoleButTheVirtualBoyHasAPreset() {
        val systems = shipped.games.keys
        for (system in listOf("nes", "snes", "gb", "gbc", "gba", "genesis", "segacd", "mastersystem", "gamegear", "sg1000", "pcengine",
            "pcenginecd", "n64", "ps1", "ps2", "ps3", "psp", "dreamcast", "gc", "xbox", "switch", "wiiu", "ds", "3ds", "arcade",
            "neogeomvs", "atari2600", "atari5200", "atari7800", "jaguar", "saturn", "wii", "wonderswan", "wonderswancolor",
            "sega32x", "atarilynx", "msx")) {
            assertTrue(system, "system:$system" in systems)
            assertNotNull(system, Library.systemFor(system))
            assertEquals(system, Library.systemKey(system))
        }
        for (key in systems) assertTrue(key, RomScope.valid(key))
        val ownShape = setOf("system:ds", "system:3ds", "system:arcade")
        assertTrue(systems.filter { it !in ownShape }.all { SessionDisplay.gameSize(listOf(it)) != null })
        assertNull(SessionDisplay.gameSize(listOf("system:arcade")))
        assertNotNull(SessionDisplay.gameSize(listOf("system:virtualboy")))
        assertFalse("system:virtualboy" in systems)
    }

    @Test fun everyPresetHasBothArrangementsItsPicturesAndItsKeys() {
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        val shippedPictures = app.assets.list("console-presets/keys")!!.toSet()
        assertEquals(shippedPictures, pictures.list()!!.toSet())
        val used = mutableSetOf<String>()
        for (preset in presets) {
            val layout = library.layout(preset.id, InputRole.PRIMARY)!!
            assertTrue(preset.id, layout.editable && layout.overlay && layout.elements.isNotEmpty())
            assertEquals(preset.id, layout.elements.map { it.id }.toSet(), layout.rotated.map { it.id }.toSet())
            for (element in layout.elements + layout.rotated) if (element.image.isNotEmpty()) {
                used += element.image
                assertTrue("${preset.id} ${element.image}", InputButtonImages.file(app, element.image)!!.length() > 0)
            }
            val actions = library.preset(library.profile(preset.id).binding(InputRole.PRIMARY))
            for (element in layout.elements.filter { it.id.startsWith("x.") })
                assertTrue("${preset.id} ${element.id}", (actions.action(element) as InputAction.Keys).codes.isNotEmpty())
            assertTrue(preset.id, layout.elements.filter { it.toggle }.all { it.id == "x.ff" })
        }
        assertEquals(shippedPictures, used)
        val gameCube = library.layout("console.gamecube", InputRole.PRIMARY)!!
        assertEquals("cp_gc_c.png", gameCube.elements.single { it.control == InputControl.RS }.image)
        val n64 = library.preset("console.n64.buttons")
        assertEquals(InputAction.Native(InputControl.LT), n64.elements["console.n64.z1"])
        assertEquals(InputAction.Keys(listOf(42, 63)), library.preset("console.xbox.buttons").elements["x.save"])
    }

    @Test fun heldUprightThePictureIsFullWidthAndTheControlsStayBelowIt() {
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        val covered = mutableListOf<String>()
        for (phone in listOf("w360dp-h800dp-xxhdpi", "w360dp-h640dp-xxhdpi", "w360dp-h640dp-xhdpi", "w320dp-h568dp-xhdpi", "w411dp-h914dp-xxhdpi")) {
            RuntimeEnvironment.setQualifiers(phone)
            val (width, height) = app.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
            assertTrue(phone, height > width)
            for ((system, choice) in library.games) {
                val (w, h) = SessionDisplay.gameSize(listOf(system)) ?: continue
                val picture = width * h / w
                val controls = OnScreenLayout.elements(app, library.layout(choice.profile!!, InputRole.PRIMARY), width, height, Rect(), inGame = true)
                assertTrue(system, controls.isNotEmpty())
                val top = controls.minOf { it.y * height }
                if (top < picture) covered += "$system on ${width}x$height: controls from ${top.toInt()}, picture to $picture"
            }
        }
        assertEquals(emptyList<String>(), covered)
    }

    private val screens = listOf("w360dp-h800dp-xxhdpi", "w360dp-h640dp-xxhdpi", "w320dp-h568dp-xhdpi", "w411dp-h914dp-xxhdpi",
        "w724dp-h784dp-xxhdpi", "w784dp-h724dp-xxhdpi", "w800dp-h360dp-xxhdpi")

    // A control is tied to a third of the screen by its centre: a d-pad that spans two thirds loses an arm on a wider screen.
    @Test fun aDpadKeepsItsArmsTogetherOnEveryScreen() {
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        val broken = mutableListOf<String>()
        for (screen in screens) {
            RuntimeEnvironment.setQualifiers(screen)
            val (width, height) = app.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
            for (preset in library.profiles.filter { it.id.startsWith("console.") }) {
                val arms = OnScreenLayout.elements(app, library.layout(preset.id, InputRole.PRIMARY), width, height, Rect(), inGame = true)
                    .filter { it.control in setOf(InputControl.UP, InputControl.DOWN, InputControl.LEFT, InputControl.RIGHT) }
                    .associateBy { it.control }
                if (arms.isEmpty()) continue
                if (apart(arms, width, height)) broken += "${preset.id} on ${width}x$height"
            }
        }
        assertEquals(emptyList<String>(), broken)
    }

    // The app draws the four arms as one cross when their centres line up; cells a little larger than their spacing overlap
    // into it, while a gap beside the centre shows as arms apart.
    private fun apart(arms: Map<InputControl, InputSurfaceElement>, width: Int, height: Int): Boolean {
        val up = arms.getValue(InputControl.UP)
        val down = arms.getValue(InputControl.DOWN)
        val left = arms.getValue(InputControl.LEFT)
        val right = arms.getValue(InputControl.RIGHT)
        fun cx(e: InputSurfaceElement) = (e.x + e.width / 2) * width
        fun cy(e: InputSurfaceElement) = (e.y + e.height / 2) * height
        val lined = listOf(cx(up) - cx(down), cy(left) - cy(right), cx(up) - (cx(left) + cx(right)) / 2, cy(left) - (cy(up) + cy(down)) / 2)
        val gaps = listOf(up.x - left.x - left.width, right.x - up.x - up.width).map { it * width } +
            listOf(left.y - up.y - up.height, down.y - left.y - left.height).map { it * height }
        return lined.any { kotlin.math.abs(it) > 2f } || gaps.any { it > 2f }
    }

    // An open foldable held sideways is nearly square: a 4:3 picture or two DS screens side by side fill its width, so the
    // controls go below them as on an upright phone.
    @Test fun onANearlySquareScreenTheDpadsHoldTogetherAndTheDsScreensStayClear() {
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        RuntimeEnvironment.setQualifiers("w1104dp-h920dp-xhdpi")
        val (width, height) = app.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        assertEquals(2208 to 1840, width to height)
        val broken = mutableListOf<String>()
        for (preset in library.profiles.filter { it.id.startsWith("console.") }) {
            val arms = OnScreenLayout.elements(app, library.layout(preset.id, InputRole.PRIMARY), width, height, Rect(), inGame = true)
                .filter { it.control in setOf(InputControl.UP, InputControl.DOWN, InputControl.LEFT, InputControl.RIGHT) }
                .associateBy { it.control }
            if (arms.isNotEmpty() && apart(arms, width, height)) broken += preset.id
        }
        assertEquals(emptyList<String>(), broken)
        val (w, h) = SessionDisplay.gameSize(listOf("system:ds"), SessionDisplay.DsPair.BESIDE)!!
        val screens = width * h / w
        val controls = OnScreenLayout.elements(app, library.activeLayout(false, InputRole.PRIMARY, "system:ds"), width, height, Rect(), inGame = true)
        val covering = controls.filter { it.y * height < screens }.map { it.id }
        assertEquals(emptyList<String>(), covering)
    }

    // A DS game keeps the arrangement it started with when the phone folds, so its picture is fitted clear of the controls
    // of the new posture: folded and sideways after starting open, open after starting folded.
    @Test fun aDsPictureOfAnotherPostureFitsClearOfTheControlsAtNearlyTheSizeOfAFreshStart() {
        ConsolePresets.ensure(app)
        val layout = InputLibraries.read(app).activeLayout(false, InputRole.PRIMARY, "system:ds")
        for ((screen, kept) in listOf("w807dp-h360dp-xxhdpi" to SessionDisplay.DsPair.BESIDE,
            "w724dp-h784dp-xxhdpi" to SessionDisplay.DsPair.STACKED, "w784dp-h724dp-xxhdpi" to SessionDisplay.DsPair.STACKED)) {
            RuntimeEnvironment.setQualifiers(screen)
            val (width, height) = app.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
            val controls = OnScreenLayout.elements(app, layout, width, height, Rect(), inGame = true)
            val aspect = kept.size.first.toFloat() / kept.size.second
            val space = OnScreenLayout.clear(controls, width, height, aspect)
            val pictureWidth = minOf(space.width().toFloat(), space.height() * aspect)
            val left = space.left + (space.width() - pictureWidth) / 2
            val covering = controls.filter { it.control != InputControl.QAM && it.x * width < left + pictureWidth &&
                (it.x + it.width) * width > left && it.y * height < space.top + pictureWidth / aspect }.map { it.id }
            assertEquals(screen, emptyList<String>(), covering)
            val fresh = SessionDisplay.DsPair.entries.first { it != kept }.size
            val freshScreen = minOf(width.toFloat(), height.toFloat() * fresh.first / fresh.second) / if (fresh == SessionDisplay.DsPair.BESIDE.size) 2 else 1
            val keptScreen = pictureWidth / if (kept == SessionDisplay.DsPair.BESIDE) 2 else 1
            assertTrue("$screen: $keptScreen of $freshScreen", keptScreen > freshScreen * 0.8f)
        }
    }

    @Test fun noControlSitsUnderTheHideButton() {
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        val covered = mutableListOf<String>()
        for (screen in screens) {
            RuntimeEnvironment.setQualifiers(screen)
            val metrics = app.resources.displayMetrics
            val (width, height) = metrics.widthPixels to metrics.heightPixels
            // OnScreenControls gives the hide button the touches 26 dp around a centre 34 dp from the left and the bottom.
            val near = 8 * metrics.density
            val far = 60 * metrics.density
            for (preset in library.profiles.filter { it.id.startsWith("console.") })
                for (control in OnScreenLayout.elements(app, library.layout(preset.id, InputRole.PRIMARY), width, height, Rect(), inGame = true)) {
                    val left = control.x * width
                    val top = control.y * height
                    val right = left + control.width * width
                    val bottom = top + control.height * height
                    val reaches = if (control.kind == InputElementKind.STICK) {
                        val x = ((left + right) / 2).coerceIn(near, far) - (left + right) / 2
                        val y = ((top + bottom) / 2).coerceIn(height - far, height - near) - (top + bottom) / 2
                        x * x + y * y < (right - left) * (right - left) / 4
                    } else left < far && right > near && bottom > height - far && top < height - near
                    if (reaches) covered += "${preset.id} ${control.id} on ${width}x$height"
                }
        }
        assertEquals(emptyList<String>(), covered)
    }

    @Test fun aLibraryTheUserBuiltKeepsEveryLayoutAndChoice() {
        var mine = InputLibraries.read(app).duplicateProfile(InputProfile.GAME, "My pad", "mine")
        val layout = mine.layout("mine", InputRole.PRIMARY)!!
        mine = mine.withLayout(layout.copy(elements = layout.elements + InputSurfaceElement(InputControl.A, .4f, .4f, .1f, .1f, id = "turbo")))
            .withScopeProfile("system:nes", "mine").withScopeProfile("rom:snes/Chrono Trigger.sfc", "mine")
        InputLibraries.update(app) { mine }
        val before = InputLibraries.read(app)

        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)

        assertEquals(before.profiles, library.profiles.take(before.profiles.size))
        assertEquals(before.layouts, library.layouts.take(before.layouts.size))
        assertEquals(before.bindings, library.bindings.take(before.bindings.size))
        assertEquals(before.selections, library.selections)
        assertEquals("mine", library.games.getValue("system:nes").profile)
        assertEquals("mine", library.games.getValue("rom:snes/Chrono Trigger.sfc").profile)
        assertTrue(library.profiles.any { it.id == "console.nes" })
        assertEquals("console.snes", library.games.getValue("system:snes").profile)
        assertEquals("mine", library.activeId(false, library.governing(listOf("rom:snes/Chrono Trigger.sfc", "system:snes"))))
        assertTrue(library.layout("mine", InputRole.PRIMARY)!!.elements.any { it.id == "turbo" })
    }

    @Test fun aPresetTheUserEditedRemovedOrSwappedIsNotPutBack() {
        ConsolePresets.ensure(app)
        InputLibraries.update(app) { library ->
            val nes = library.layout("console.nes", InputRole.PRIMARY)!!
            library.withLayout(nes.copy(elements = nes.elements.filterNot { it.id == "x.ff" }))
                .removeProfile("console.xbox").removeLayout("console.xbox.layout")
                .withScopeProfile("system:gba", null).withScopeProfile("system:psp", "console.playstation")
        }
        val edited = InputLibraries.read(app)
        assertNull(edited.games["system:xbox"])

        restart()
        ConsolePresets.ensure(app)
        assertEquals(edited, InputLibraries.read(app))

        newRevision()
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        assertEquals(edited, library)
        assertTrue(library.layout("console.nes", InputRole.PRIMARY)!!.elements.none { it.id == "x.ff" })
        assertEquals("console.playstation", library.games.getValue("system:psp").profile)
    }

    // Stands in for an earlier app: the stored preset and picture are older ones, recorded as what that app wrote.
    private fun shippedEarlier(preset: String, picture: String) {
        InputLibraries.update(app) { library ->
            val layout = library.layout(preset, InputRole.PRIMARY)!!
            val bindings = library.preset(library.profile(preset).binding(InputRole.PRIMARY))
            library.withLayout(layout.copy(elements = layout.elements.map { it.copy(x = it.x * .9f) }))
                .withPreset(bindings.copy(name = "Earlier", elements = bindings.elements - bindings.elements.keys.first()))
        }
        File(pictures, picture).writeText("earlier")
        val records = prefs.getStringSet("consolePresetsShipped", null)!!.filterNot { it.startsWith("preset:$preset=") || it.startsWith("picture:$picture=") } +
            "preset:$preset=${ConsolePresets.fingerprint(InputLibraries.read(app), preset)}" +
            "picture:$picture=${java.security.MessageDigest.getInstance("SHA-256").digest("earlier".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)}"
        prefs.edit().putStringSet("consolePresetsShipped", records.toSet()).commit()
    }

    @Test fun aPresetAndPictureLeftAsAnEarlierAppWroteThemTakeTheNewRevision() {
        ConsolePresets.ensure(app)
        shippedEarlier("console.saturn", "cp_nes_a.png")
        InputLibraries.update(app) { it.withScopeProfile("system:sg1000", "console.saturn") }
        val chosen = InputLibraries.read(app).games

        newRevision()
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)

        assertEquals(shipped.layout("console.saturn", InputRole.PRIMARY)!!.elements, library.layout("console.saturn", InputRole.PRIMARY)!!.elements)
        assertEquals(shipped.preset("console.saturn.buttons"), library.preset("console.saturn.buttons"))
        assertEquals(chosen, library.games)
        val asShipped = app.assets.open("console-presets/keys/cp_nes_a.png").use { it.readBytes() }
        assertTrue(asShipped.contentEquals(File(pictures, "cp_nes_a.png").readBytes()))

        InputLibraries.update(app) { it.withPreset(it.preset("console.saturn.buttons").copy(name = "Mine")) }
        val edited = InputLibraries.read(app)
        newRevision()
        ConsolePresets.ensure(app)
        assertEquals(edited, InputLibraries.read(app))
    }

    @Test fun aFieldTheFormatGainsAtItsDefaultLeavesTheFingerprintAsItWas() {
        val before = org.json.JSONObject("""{"id":"x.ff","x":0.5,"toggle":true,"codes":[57]}""")
        val after = org.json.JSONObject("""{"toggle":true,"turbo":false,"id":"x.ff","x":0.5,"codes":[57],"extra":{},"label":""}""")
        assertEquals(ConsolePresets.canonical(before), ConsolePresets.canonical(after))
        assertFalse(ConsolePresets.canonical(before) == ConsolePresets.canonical(org.json.JSONObject("""{"id":"x.ff","x":0.5,"toggle":false,"codes":[57]}""")))
    }

    @Test fun anAppThatAddedPresetsBeforeTheyWereRecordedRecordsThemOnItsNextStart() {
        ConsolePresets.ensure(app)
        val recorded = prefs.getStringSet("consolePresetsShipped", null)!!.toSet()
        assertEquals(presets.size, recorded.count { it.startsWith("preset:") })
        prefs.edit().remove("consolePresetsShipped").commit()
        val before = InputLibraries.read(app)

        restart()
        ConsolePresets.ensure(app)

        assertEquals(recorded, prefs.getStringSet("consolePresetsShipped", null))
        assertEquals(before, InputLibraries.read(app))
    }

    @Test fun anEarlierPresetTheUserThenChangedStaysTheirs() {
        ConsolePresets.ensure(app)
        shippedEarlier("console.saturn", "cp_nes_a.png")
        InputLibraries.update(app) { library ->
            val layout = library.layout("console.saturn", InputRole.PRIMARY)!!
            library.withLayout(layout.copy(elements = layout.elements.drop(1)))
        }
        File(pictures, "cp_nes_a.png").writeText("mine")
        val before = InputLibraries.read(app)

        newRevision()
        ConsolePresets.ensure(app)

        assertEquals(before, InputLibraries.read(app))
        assertEquals("mine", File(pictures, "cp_nes_a.png").readText())
    }

    @Test fun presetsInstalledByHandUnderTheSameNamesAreLeftAsTheyAre() {
        InputLibraries.update(app) { library ->
            val nes = shipped.layout("console.nes", InputRole.PRIMARY)!!
            val own = nes.copy(elements = nes.elements.filter { it.kind != InputElementKind.STICK }.take(5))
            val bindings = shipped.preset("console.nes.buttons").copy(elements = emptyMap())
            library.copy(layouts = library.layouts + own, bindings = library.bindings + bindings,
                profiles = library.profiles + shipped.profile("console.nes").copy(parts = library.profile(InputProfile.GAME).parts +
                    (InputRole.PRIMARY to shipped.profile("console.nes").parts.getValue(InputRole.PRIMARY))))
        }
        File(pictures.apply { mkdirs() }, "cp_nes_a.png").writeText("mine")
        val before = InputLibraries.read(app)

        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)

        assertEquals(before.layout("console.nes", InputRole.PRIMARY), library.layout("console.nes", InputRole.PRIMARY))
        assertEquals(5, library.layout("console.nes", InputRole.PRIMARY)!!.elements.size)
        assertEquals("console.nes", library.games.getValue("system:nes").profile)
        assertEquals("mine", File(pictures, "cp_nes_a.png").readText())
        assertEquals(29, library.profiles.count { it.id.startsWith("console.") })
    }

    @Test fun aFullLibraryIsLeftAloneAndReadsAsBefore() {
        InputLibraries.update(app) { library ->
            var full = library
            repeat(62) { full = full.duplicateProfile(InputProfile.GAME, "Copy $it", "copy$it", sharePhysical = true) }
            full
        }
        val before = InputLibraries.read(app)
        assertEquals(64, before.profiles.size)

        ConsolePresets.ensure(app)
        assertEquals(before, InputLibraries.read(app))

        InputLibraries.update(app) { it.removeProfile("copy0") }
        newRevision()
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        assertEquals(listOf("console.nes"), library.profiles.map { it.id }.filter { it.startsWith("console.") })
        assertEquals("console.nes", library.games.getValue("system:nes").profile)
        assertFalse("system:snes" in library.games)
    }

    @Test fun aConsolesChoiceThatFoundNoRoomComesOnceThereIsRoom() {
        val games = (0 until 512).associate { "game:$it" to com.droiddeck.launcher.input.GameInput("Game $it") }
        val first = ConsolePresets.merge(InputLibraries.read(app).copy(games = games), shipped, emptySet(), setOf("system:nes"))
        assertFalse(first.complete)
        assertFalse("system:nes" in first.offered)
        val later = ConsolePresets.merge(first.library.copy(games = games - "game:0"), shipped, first.offered, setOf("system:nes"))
        assertTrue(later.complete)
        assertEquals("console.nes", later.library.games.getValue("system:nes").profile)
    }

    @Test fun aLibraryTheAppCannotReadIsNotReplacedByThePresets() {
        ConsolePresets.ensure(app)
        val unreadable = """{"version":14,"profiles":"mine"}"""
        prefs.edit().putString("library", unreadable).commit()

        newRevision()
        ConsolePresets.ensure(app)

        assertEquals(unreadable, prefs.getString("library", null))
        assertFalse(InputLibraries.hasLibraryRecovery(app))
        assertEquals("an earlier app", prefs.getString("consolePresets", null))
    }

    @Test fun afterTheAppReplacesALibraryItCannotReadThePresetsAreOfferedAgainOnce() {
        ConsolePresets.ensure(app)
        prefs.edit().putString("library", """{"version":14,"profiles":"mine"}""").commit()
        InputLibraries.update(app) { it }
        assertTrue(InputLibraries.hasLibraryRecovery(app))
        assertEquals(listOf("game", "desktop"), InputLibraries.read(app).profiles.map { it.id })

        restart()
        ConsolePresets.ensure(app)
        val library = InputLibraries.read(app)
        assertEquals(presets.map { it.id }, library.profiles.map { it.id }.filter { it.startsWith("console.") })
        assertEquals(systems(shipped), systems(library))
        assertEquals(app.assets.list("console-presets/keys")!!.size, pictures.list()!!.size)

        InputLibraries.update(app) { it.removeProfile("console.xbox").removeLayout("console.xbox.layout") }
        val edited = InputLibraries.read(app)
        restart()
        ConsolePresets.ensure(app)
        assertEquals(edited, InputLibraries.read(app))
    }

    @Test fun theShippedFileIsALibraryTheAppCanStore() {
        assertEquals(shipped, InputLibraries.decode(InputLibraries.encode(shipped)))
        assertTrue(InputLibraries.encode(shipped).length < 400_000)
        assertTrue(app.assets.open("console-presets/revision").bufferedReader().use { it.readText() }.trim().matches(Regex("[0-9a-f]{16}")))
    }

    @Test fun resetPositionsOfAPresetOrItsCopyGoesBackToThePresetNotTheGamepad() {
        val snes = shipped.layouts.first { it.id == "console.snes.layout" }
        val dragged = snes.copy(elements = snes.elements.map { it.copy(x = 0f, y = 0f) })
        assertEquals(snes, ConsolePresets.shippedLayout(app, dragged))
        val copy = shipped.withLayout(dragged).copyLayout(snes.id, "Mine", "mine").layouts.first { it.id == "mine" }
        assertEquals(InputLibraries.OVERLAY, copy.origin)
        assertEquals(snes, ConsolePresets.shippedLayout(app, copy))
        assertEquals(snes, ConsolePresets.shippedLayout(app, copy.copy(style = copy.style.copy(tint = 0x12345678))))
        assertNull(ConsolePresets.shippedLayout(app, shipped.layouts.first { it.id == InputLibraries.OVERLAY }))
    }
}
