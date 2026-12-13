package com.artesdev.fluxcommand

import android.content.Intent
import android.util.Log
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import flux.*
import kotlin.system.measureNanoTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Journeys {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun field() = ui.onNode(hasSetTextAction())

    private fun waitFor(text: String) {
        ui.waitUntil(8000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun calculatorPrefixesUpdateLiveWithoutEnter() {
        field().performTextInput("eq 5+5")
        waitFor("10")
        ui.onAllNodesWithText("10").onFirst().assertIsDisplayed()
        field().performTextReplacement("=5+6")
        waitFor("11")
        ui.onAllNodesWithText("11").onFirst().assertIsDisplayed()
        ui.onNodeWithText("10").assertDoesNotExist()
        ui.onNodeWithText("Results").assertDoesNotExist()
        field().assertIsFocused()
    }

    @Test
    fun keyboardCalculationAndRecreation() {
        field().performTextReplacement("99/3")
        waitFor("33")
        field().performKeyInput { pressKey(Key.Enter) }
        waitFor("Results")
        ui.activityRule.scenario.recreate()
        waitFor("Results")
        field().assertTextContains("99/3")
        ui.onAllNodesWithText("33").onFirst().assertIsDisplayed()
    }

    @Test
    fun selectWithArrowKeys() {
        field().performTextReplacement("bat")
        waitFor("Battery report")
        field().performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionUp)
            pressKey(Key.Enter)
        }
        waitFor("Temperature")
        ui.onAllNodesWithText("Temperature").onFirst().assertIsDisplayed()
    }

    @Test
    fun appIndexAndMenu() {
        field().performTextReplacement("open com.android.settings")
        waitFor("com.android.settings")
        ui.onAllNodesWithContentDescription("Actions for Settings").onFirst().performClick()
        waitFor("Copy command")
        ui.onNodeWithText("App settings").assertExists()
    }

    @Test
    fun settingsPage() {
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Macros")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Create macro")
        ui.onNodeWithText("Create macro")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.onNodeWithText("Save macro").assertExists()
    }

    @Test
    fun exactCommandOutranksRelatedSetting() {
        field().performTextReplacement("battery")
        waitFor("Battery report")
        field().performKeyInput { pressKey(Key.Enter) }
        waitFor("Temperature")
    }

    @Test
    fun assistantOpensFreshPaletteWithoutUsingExtras() {
        val assist = Intent(Intent.ACTION_ASSIST)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setPackage(ui.activity.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("query", "timeout 10m")
        Assert.assertEquals(
            MainActivity::class.java.name,
            assist.resolveActivity(ui.activity.packageManager)?.className,
        )
        field().performTextReplacement("99/3")
        waitFor("33")
        ui.runOnUiThread { ui.activity.startActivity(assist) }
        waitFor("Search apps & commands")
        field().assertIsFocused()
        ui.onNodeWithText("Confirm").assertDoesNotExist()
        ui.onNodeWithText("Results").assertDoesNotExist()
        ui.onNodeWithText("600 seconds").assertDoesNotExist()
    }

    @Test
    fun powerSetupIsDiscoverable() {
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Invocation")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Press and hold Power")
        ui.onNodeWithText("Press and hold Power").assertIsDisplayed()
    }

    @Test
    fun externalQueryRequiresInteraction() {
        ui.runOnUiThread { ui.activity.startActivity(ui.activity.paletteIntent("timeout 10m")) }
        waitFor("600 seconds")
        ui.onNodeWithText("Confirm").assertDoesNotExist()
        ui.onNodeWithText("Results").assertDoesNotExist()
    }
}

@RunWith(AndroidJUnit4::class)
class StorageAndSpeed {
    @Test
    fun reopenHistory() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "isolated-test.db"
        ctx.deleteDatabase(name)
        fun open() = Room.databaseBuilder(ctx, History::class.java, name).build()
        val one = open()
        one.visits().record("calc", 40)
        one.visits().record("calc", 41)
        one.close()
        val two = open()
        Assert.assertEquals(Visit("calc", 2, 41), two.visits().observe().first().single())
        two.visits().prune(42)
        Assert.assertTrue(two.visits().observe().first().isEmpty())
        two.close()
        ctx.deleteDatabase(name)
        Unit
    }

    @Test
    fun benchmark() {
        val r =
            Registry(
                allCommands(),
                List(500) { App("org.example.app$it", "Example app $it", true) },
                Config(),
            )
        val cases =
            listOf("sp", "ex", "restart ex", "app 127", "sett wifi", "99/3", "com.chat", "sptfy")
        repeat(120) { r.search(cases[it % cases.size]) }
        val t = List(500) { measureNanoTime { r.search(cases[it % cases.size]) } / 1e6 }.sorted()
        Log.i(
            "FluxBenchmark",
            "500 apps / 500 searches · median ${t[250]} ms · p95 ${t[475]} ms · max ${t.last()} ms",
        )
        Assert.assertTrue(t[475] < 50)
    }
}
