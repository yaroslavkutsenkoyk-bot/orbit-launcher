package dev.orbit.launcher.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Simulated touches on an app icon. Run with ./gradlew test — no phone needed. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppGesturesTest {
    @get:Rule val rule = createComposeRule()

    private class Log {
        var taps = 0
        var longPresses = 0
        var menus = 0
        var dragStarts = 0
        var drags = 0
        var dragEnds = 0
        var cancels = 0
        var lastDrag = Offset.Zero
    }

    private fun Modifier.gestures(log: Log) = appIconGestures(
        key = Unit,
        interactionSource = null,
        onTap = { log.taps++ },
        onLongPress = { log.longPresses++ },
        onMenu = { log.menus++ },
        onDragStart = { log.dragStarts++ },
        onDrag = { log.drags++; log.lastDrag = it },
        onDragEnd = { log.dragEnds++ },
        onCancel = { log.cancels++ },
    )

    private fun setIcon(log: Log, inScrollingList: Boolean = false) {
        rule.setContent {
            if (inScrollingList) {
                Column(Modifier.size(400.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.size(100.dp).testTag("icon").gestures(log))
                    Spacer(Modifier.height(2000.dp))
                }
            } else {
                Box(Modifier.size(100.dp).testTag("icon").gestures(log))
            }
        }
    }

    @Test fun tapOpensApp() {
        val log = Log(); setIcon(log)
        rule.onNodeWithTag("icon").performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, log.taps)
        assertEquals(0, log.menus + log.dragStarts)
    }

    @Test fun longPressAndReleaseShowsMenu() {
        val log = Log(); setIcon(log)
        rule.onNodeWithTag("icon").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(1, log.longPresses)
        assertEquals(1, log.menus)
        assertEquals(0, log.taps + log.dragStarts)
    }

    @Test fun longPressThenMoveDrags() {
        val log = Log(); setIcon(log)
        rule.onNodeWithTag("icon").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(0f, -40f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(1, log.dragStarts)
        assertTrue("got ${log.drags} drag moves", log.drags >= 5)
        assertEquals(1, log.dragEnds)
        assertTrue("finger moved up", log.lastDrag.y < 0f)
        assertEquals(0, log.taps + log.menus)
    }

    @Test fun dragWorksInsideScrollingList() {
        val log = Log(); setIcon(log, inScrollingList = true)
        rule.onNodeWithTag("icon").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(30f, 40f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(1, log.dragStarts)
        assertEquals(1, log.dragEnds)
        assertEquals(0, log.taps + log.menus)
    }

    @Test fun quickSwipeScrollsInsteadOfOpening() {
        val log = Log(); setIcon(log, inScrollingList = true)
        rule.onNodeWithTag("icon").performTouchInput {
            swipeUp(startY = bottom - 1f, endY = top, durationMillis = 120)
        }
        rule.waitForIdle()
        assertEquals(0, log.taps + log.longPresses + log.menus + log.dragStarts)
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Test fun longPressOnIconDoesNotAlsoLongPressTheHomeScreen() {
        val log = Log()
        var homeLongPresses = 0
        var homeTaps = 0
        rule.setContent {
            Box(
                Modifier
                    .size(400.dp)
                    .testTag("home")
                    .combinedClickable(onClick = { homeTaps++ }, onLongClick = { homeLongPresses++ }),
            ) {
                Box(Modifier.size(100.dp).testTag("icon").gestures(log))
            }
        }
        rule.onNodeWithTag("icon", useUnmergedTree = true).performTouchInput { longClick() }
        rule.onNodeWithTag("icon", useUnmergedTree = true).performTouchInput { click() }
        rule.waitForIdle()
        assertEquals("app menu shown", 1, log.menus)
        assertEquals("app opened", 1, log.taps)
        assertEquals("home menu must not open too", 0, homeLongPresses)
        assertEquals(0, homeTaps)
        // Empty space still works.
        rule.onNodeWithTag("home").performTouchInput { longClick(Offset(300f, 300f)) }
        rule.waitForIdle()
        assertEquals(1, homeLongPresses)
    }
}
