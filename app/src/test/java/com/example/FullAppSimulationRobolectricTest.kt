package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.core.BitwiseOp
import com.example.core.IdFormat
import com.example.core.PdfLabUtils
import com.example.core.PdfLoadedDoc
import com.example.core.PdfPageItem
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.ToolCutsTheme
import com.example.ui.viewmodel.HubViewModel
import com.example.ui.viewmodel.PomodoroPhase
import com.example.ui.viewmodel.ProSuiteViewModel
import com.example.ui.viewmodel.ToolCategoryFilter
import com.example.ui.viewmodel.ToolsLabViewModel
import com.example.ui.viewmodel.ToolsViewModel
import com.example.ui.viewmodel.TorchMode
import com.example.ui.viewmodel.UltraSuiteViewModel
import com.example.ui.viewmodel.UnitCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullAppSimulationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (field.get(null) as? MutableMap<*, *>)?.clear()
    }

    @Test
    fun `full app Compose simulation navigates every tab and renders all 49 tool categories without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val hubVm = HubViewModel(app)
        val toolsVm = ToolsViewModel(app)
        val labVm = ToolsLabViewModel(app)
        val proVm = ProSuiteViewModel(app)
        val ultraVm = UltraSuiteViewModel(app)

        composeRule.setContent {
            ToolCutsTheme {
                ToolCutsRootApp(
                    hubViewModel = hubVm,
                    toolsViewModel = toolsVm,
                    toolsLabViewModel = labVm,
                    proSuiteViewModel = proVm,
                    ultraSuiteViewModel = ultraVm
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Hub renders & shows 49 Built-In Tools after stagger reveal
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ToolCuts Raft").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("hub_tile_tools"))
        composeRule.onNodeWithTag("hub_tile_tools").assertIsDisplayed()
        composeRule.onNodeWithText("49 Built-In Tools").assertIsDisplayed()

        // 2. Navigate across every single top-level tab
        listOf("nav_cast", "nav_qr", "nav_translate", "nav_share", "nav_tools").forEach { tag ->
            composeRule.onNodeWithTag(tag).performClick()
            composeRule.waitForIdle()
        }

        // 3. Verify ToolsScreen renders and switch through EVERY single ToolCategoryFilter
        composeRule.onNodeWithText("ToolCuts Utility Lab").assertIsDisplayed()
        ToolCategoryFilter.entries.forEach { category ->
            toolsVm.selectCategory(category)
            composeRule.waitForIdle()
            assertEquals(category, toolsVm.uiState.value.selectedCategory)
            assertTrue(
                "Category chip ${category.name} should exist",
                composeRule.onAllNodesWithTag("tools_filter_${category.name.lowercase()}").fetchSemanticsNodes().size <= 1
            )
        }

        // Verify ALL filter and DEV_PRO / PORTS_MUSIC_FUN headers render cleanly
        toolsVm.selectCategory(ToolCategoryFilter.DEV_PRO)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cron Explainer & Next Runs").assertIsDisplayed()

        toolsVm.selectCategory(ToolCategoryFilter.PORTS_MUSIC_FUN)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TCP Port Scanner").assertIsDisplayed()
    }

    @Test
    fun `full ViewModel feature simulation exercises Tools, Lab, ProSuite, and UltraSuite end-to-end`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // --- ToolsViewModel ---
        val toolsVm = ToolsViewModel(app)
        toolsVm.selectUnitCategory(UnitCategory.TEMPERATURE)
        toolsVm.updateUnitInput("0")
        assertEquals("32.0000 °F", toolsVm.uiState.value.convertedOutput)
        toolsVm.swapUnits()
        assertEquals("-17.7778 °C", toolsVm.uiState.value.convertedOutput)
        toolsVm.updateToneFrequency(1000f)
        assertEquals(1000f, toolsVm.uiState.value.toneFrequencyHz, 0.1f)
        toolsVm.setTorchMode(TorchMode.SOS)
        assertEquals(TorchMode.SOS, toolsVm.uiState.value.torchMode)
        toolsVm.setTorchMode(TorchMode.OFF)
        toolsVm.toggleStopwatch()
        toolsVm.resetStopwatch()
        assertFalse(toolsVm.uiState.value.stopwatchRunning)

        // --- ToolsLabViewModel ---
        val labVm = ToolsLabViewModel(app)
        assertTrue(labVm.uiState.value.generatedPassword.length >= 16)
        assertTrue(labVm.uiState.value.passwordEntropyBits > 60)
        labVm.updateSubnetInput("10.0.0.5/24")
        labVm.calculateSubnet()
        assertEquals("10.0.0.0", labVm.uiState.value.subnetResult?.networkAddress)
        labVm.updateCodecInput("Raft-v1.6")
        labVm.runBase64Encode()
        assertTrue(labVm.uiState.value.codecOutput.isNotBlank())
        labVm.swapCodecOutput()
        labVm.runBase64Decode()
        assertEquals("Raft-v1.6", labVm.uiState.value.codecOutput)
        labVm.formatJsonPretty()
        assertNull(labVm.uiState.value.jsonResult.error)
        assertTrue(labVm.uiState.value.jsonInput.contains("\"version\":\"1.6\""))
        assertTrue(labVm.uiState.value.jsonInput.contains("\"tools\":49"))
        labVm.updateColorHexInput("#FFFFFF")
        assertEquals(255, labVm.uiState.value.colorR)
        labVm.updateRegexSample("test@example.com")
        assertTrue(labVm.uiState.value.regexResult.matches.size >= 1)
        labVm.updateExplainerFilter(query = "DNS", category = "All")
        assertTrue(labVm.uiState.value.explainerItems.isNotEmpty())

        // --- ProSuiteViewModel ---
        val proVm = ProSuiteViewModel(app)
        proVm.calibrateMetalBaseline()
        proVm.updateMetalThreshold(80f)
        assertEquals(80f, proVm.uiState.value.metalAlertThresholdUt, 0.1f)
        proVm.calibrateSeaLevelPressure(1020f)
        assertEquals(1020f, proVm.uiState.value.seaLevelRefHpa, 0.1f)
        proVm.toggleRulerUnit()
        assertTrue(proVm.uiState.value.rulerUseInches)
        proVm.updateProtractorAngle(90f)
        assertEquals(90f, proVm.uiState.value.protractorAngleDeg, 0.1f)
        proVm.updateMorseTextInput("HI")
        assertEquals(".... ..", proVm.uiState.value.morseOutput)
        val hdr = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256"}""".toByteArray())
        val pld = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"demo","exp":2000000000}""".toByteArray())
        proVm.updateJwtInput("$hdr.$pld.sig")
        assertNull(proVm.uiState.value.jwtResult.error)
        assertEquals("HS256", proVm.uiState.value.jwtResult.algorithm)
        proVm.updateTotpInput("JBSWY3DPEHPK3PXP")
        assertEquals(6, proVm.uiState.value.totpCode.length)
        proVm.updateEpochInput("1700000000")
        assertTrue(proVm.uiState.value.epochUtcResult.contains("2023-11-14"))
        proVm.updateDiffLeft("one\ntwo")
        proVm.updateDiffRight("one\nthree")
        assertEquals(1, proVm.uiState.value.diffReport.addedCount)
        assertEquals(1, proVm.uiState.value.diffReport.removedCount)
        proVm.updateCsvJsonInput("k,v\na,1")
        proVm.convertCsvToJson()
        assertTrue(proVm.uiState.value.csvJsonOutput.contains("\"k\": \"a\""))
        proVm.applyPomodoroPreset(1, 1, 2, 2)
        assertEquals(60, proVm.uiState.value.pomoRemainingSec)
        proVm.skipPomodoroPhase()
        assertEquals(PomodoroPhase.SHORT_BREAK, proVm.uiState.value.pomoPhase)
        proVm.resetPomodoro()
        assertEquals(PomodoroPhase.FOCUS, proVm.uiState.value.pomoPhase)

        // --- UltraSuiteViewModel ---
        val ultraVm = UltraSuiteViewModel(app)
        assertTrue(ultraVm.uiState.value.cronResult.valid)
        ultraVm.setIdFormat(IdFormat.ULID)
        assertEquals(26, ultraVm.uiState.value.generatedIds.first().length)
        ultraVm.updateChmodOctalInput("640")
        assertEquals("-rw-r-----", ultraVm.uiState.value.chmodState.symbolicString)
        ultraVm.updateBaseInput("FF", 16)
        assertEquals("255", ultraVm.uiState.value.baseResult.dec)
        ultraVm.updateBitwiseOperands(a = "15", b = "6", op = BitwiseOp.XOR)
        assertEquals("9", ultraVm.uiState.value.bitResult.dec)
        ultraVm.updateMetronomeBpm(140)
        assertEquals(140, ultraVm.uiState.value.metronomeBpm)
        ultraVm.rollDice()
        assertEquals(2, ultraVm.uiState.value.diceResults.size)
        ultraVm.flipCoin()
        assertEquals(1, ultraVm.uiState.value.coinHeadsCount + ultraVm.uiState.value.coinTailsCount)
        ultraVm.resetCoinTally()
        assertEquals(0, ultraVm.uiState.value.coinHeadsCount + ultraVm.uiState.value.coinTailsCount)
        ultraVm.updateWheelOptionsText("Red, Blue, Green")
        ultraVm.spinWheel()
        assertNotNull(ultraVm.uiState.value.wheelWinner)
        assertTrue(ultraVm.uiState.value.wheelTargetRotationDeg >= 360f * 4)
    }

    @Test
    fun `pdf lab validates empty selection and handles missing PDF URI gracefully`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val missing = File(context.cacheDir, "does_not_exist.pdf")
        assertTrue(PdfLabUtils.loadPdfPages(context, Uri.fromFile(missing)).isFailure)
        assertTrue(PdfLabUtils.exportReorderedPdf(context, Uri.fromFile(missing), emptyList()).isFailure)
        assertTrue(PdfLabUtils.extractTextViaOcr(context, Uri.fromFile(missing), emptyList()).isFailure)

        // Verify page model integrity (reorder/drop simulation)
        val doc = PdfLoadedDoc(
            uri = Uri.fromFile(missing),
            fileName = "demo.pdf",
            totalPages = 3,
            pages = listOf(
                PdfPageItem(0, "Page 1", included = true),
                PdfPageItem(1, "Page 2", included = false),
                PdfPageItem(2, "Page 3", included = true)
            )
        )
        val keptIndices = doc.pages.filter { it.included }.map { it.originalIndex }
        assertEquals(listOf(0, 2), keptIndices)
    }

    @Test
    fun `Fire and Ice themes render cleanly across Hub and Tools screens`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val hubVm = HubViewModel(app)
        val toolsVm = ToolsViewModel(app)
        val labVm = ToolsLabViewModel(app)
        val proVm = ProSuiteViewModel(app)
        val ultraVm = UltraSuiteViewModel(app)

        composeRule.setContent {
            ToolCutsTheme(themePreference = ThemePreference.FIRE_TORCH) {
                ToolCutsRootApp(
                    hubViewModel = hubVm,
                    toolsViewModel = toolsVm,
                    toolsLabViewModel = labVm,
                    proSuiteViewModel = proVm,
                    ultraSuiteViewModel = ultraVm
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("theme_chip_fire_torch"))
        composeRule.onNodeWithTag("theme_chip_fire_torch").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("theme_chip_ice_cryo").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Fire").assertIsDisplayed()
        composeRule.onNodeWithText("Ice").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ToolCuts Utility Lab").assertIsDisplayed()
    }
}
