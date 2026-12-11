package com.ysplayer

import android.os.Looper
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.media3.session.MediaSessionService
import com.ysplayer.data.Work
import com.ysplayer.playback.PlaybackService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], application = YsApplication::class)
class ActivitySmokeTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun createsComposeActivityAndClosesCleanly() = withMainActivity { activity ->
        assertNotNull(activity.window.decorView)
        assertFalse(activity.isFinishing)
    }

    @Test fun returnFromWorkPreservesFilteredListAndGridPositions() {
        val app = RuntimeEnvironment.getApplication() as YsApplication
        runBlocking {
            app.database.library().putWorks(List(40) { index ->
                Work("work-$index", "Work %02d".format(index), favorite = index % 2 == 0)
            })
        }
        withMainActivity { activity ->
            compose.waitUntil(5_000) { compose.onAllNodesWithText("40 部作品").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("筛选作品").performClick()
            compose.onNodeWithTag("library_filter_favorite").performClick()
            compose.onNodeWithText("应用").performClick()

            compose.onNodeWithTag("library_list").performScrollToIndex(10)
            val listWork = compose.onNodeWithText("Work 20")
            val listTop = listWork.fetchSemanticsNode().boundsInRoot.top
            listWork.performClick()
            compose.onNodeWithText("作品详情").assertIsDisplayed()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("20 部作品 · 已筛选").assertIsDisplayed()
            listWork.assertIsDisplayed()
            assertEquals(listTop, listWork.fetchSemanticsNode().boundsInRoot.top, 0f)

            compose.onNodeWithContentDescription("双列封面视图").performClick()
            compose.onNodeWithTag("library_grid").performScrollToIndex(12)
            val gridWork = compose.onNodeWithTag("grid_work_work-24")
            val gridTop = gridWork.fetchSemanticsNode().boundsInRoot.top
            gridWork.performClick()
            compose.onNodeWithText("作品详情").assertIsDisplayed()
            compose.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("20 部作品 · 已筛选").assertIsDisplayed()
            gridWork.assertIsDisplayed()
            assertEquals(gridTop, gridWork.fetchSemanticsNode().boundsInRoot.top, 0f)
        }
    }

    private fun withMainActivity(check: (MainActivity) -> Unit) {
        val app = RuntimeEnvironment.getApplication() as YsApplication
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            // Robolectric does not bind manifest services automatically. Supply the real
            // MediaSession binder instead of its default null placeholder.
            val binder = service.get().onBind(Intent(app, PlaybackService::class.java).setAction(MediaSessionService.SERVICE_INTERFACE))
            assertNotNull(binder)
            shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), binder)
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
            try {
                shadowOf(Looper.getMainLooper()).idle()
                check(activity.get())
            } finally { activity.pause().stop().destroy() }
        } finally {
            service.destroy()
            app.database.close()
        }
    }
}
