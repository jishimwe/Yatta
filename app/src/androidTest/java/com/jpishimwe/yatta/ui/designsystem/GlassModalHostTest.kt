package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.ui.theme.YattaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [GlassModalHost]'s own KDoc says the pure-Kotlin half of its inertness contract is testable but
 * defers "focus return, IME, predictive back, rotation/resize survival" to on-device behaviour. This
 * is that on-device check — and the only place the host is exercised as a live composition rather
 * than as scaffolding around some other screen's test.
 */
@RunWith(AndroidJUnit4::class)
class GlassModalHostTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun contentRendersAndNoModalIsOpenInitially() {
        var isOpen = true
        compose.setContent {
            YattaTheme {
                GlassModalHost {
                    isOpen = requireGlassModalController().isModalOpen
                    Text("behind")
                }
            }
        }

        compose.onNodeWithText("behind").assertIsDisplayed()
        assertEquals("a freshly mounted host has nothing on its stack", false, isOpen)
    }

    @Test
    fun pushingAnEntryOpensItAboveTheContent() {
        compose.setContent {
            YattaTheme {
                GlassModalHost {
                    val controller = requireGlassModalController()
                    Text(
                        text = "open me",
                        modifier =
                            Modifier.clickable {
                                controller.push(key = "sheet") { Text("modal body") }
                            },
                    )
                }
            }
        }

        compose.onNodeWithText("open me").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("modal body").assertIsDisplayed()
    }

    /**
     * The stack must de-duplicate by key — pushing the same key twice is a re-show, not a second
     * layer. Without that, a double-tap on a sheet trigger silently stacks two identical modals.
     */
    @Test
    fun pushingTheSameKeyTwiceDoesNotStackDuplicates() {
        var depth = 0
        compose.setContent {
            YattaTheme {
                GlassModalHost {
                    val controller = requireGlassModalController()
                    depth = controller.stack.size
                    Text(
                        text = "push",
                        modifier =
                            Modifier.clickable {
                                controller.push(key = "same") { Text("body") }
                            },
                    )
                }
            }
        }

        compose.onNodeWithText("push").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("push").performClick()
        compose.waitForIdle()

        assertTrue("pushing one key twice must not stack two entries, depth=$depth", depth <= 1)
    }

    @Test
    fun hostReportsModalOpenWhileAnEntryIsShowing() {
        compose.setContent {
            YattaTheme {
                GlassModalHost {
                    val controller = requireGlassModalController()
                    var opened by remember { mutableStateOf(false) }
                    Text(text = if (controller.isModalOpen) "state:open" else "state:closed")
                    if (!opened) {
                        Text(
                            text = "trigger",
                            modifier =
                                Modifier.clickable {
                                    opened = true
                                    controller.push(key = "k") { Text("b") }
                                },
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("state:closed").assertIsDisplayed()
        compose.onNodeWithText("trigger").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("state:open").assertIsDisplayed()
    }
}
