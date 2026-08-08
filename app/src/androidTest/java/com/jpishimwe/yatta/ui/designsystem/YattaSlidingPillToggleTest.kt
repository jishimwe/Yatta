package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.ui.setYattaContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `YattaSlidingPillToggle`'s semantics (B1): each option must announce itself as a choice —
 * `Role.RadioButton`, grouped by its `groupName`, with the correct selected state — rather than a
 * bare label TalkBack can't place in context ("LTR, double-tap to activate" with no group and no
 * selected state).
 */
@RunWith(AndroidJUnit4::class)
class YattaSlidingPillToggleTest {
    @get:Rule
    val compose = createComposeRule()

    private val options = listOf("LTR", "RTL")

    private fun setContent(
        selected: String = "LTR",
        onSelected: (String) -> Unit = {},
    ) {
        compose.setYattaContent {
            YattaSlidingPillToggle(
                options = options,
                selectedOption = selected,
                onOptionSelected = onSelected,
                groupName = "Reading",
                labelProvider = { it },
            )
        }
    }

    @Test
    fun selectedOptionReportsIsSelectedAndTheOthersDoNot() {
        setContent(selected = "LTR")

        compose.onNodeWithContentDescription("Reading, LTR").assertIsSelected()
        compose.onNodeWithContentDescription("Reading, RTL").assertIsNotSelected()
    }

    @Test
    fun eachOptionAnnouncesItsGroupAndValue() {
        setContent()

        compose.onNodeWithContentDescription("Reading, LTR").assertExists()
        compose.onNodeWithContentDescription("Reading, RTL").assertExists()
    }

    @Test
    fun pickingAnOptionByItsAnnouncementInvokesTheCallback() {
        var picked: String? = null
        setContent(selected = "LTR", onSelected = { picked = it })

        compose.onNodeWithContentDescription("Reading, RTL").performClick()
        compose.waitForIdle()

        assertEquals("RTL", picked)
    }
}
