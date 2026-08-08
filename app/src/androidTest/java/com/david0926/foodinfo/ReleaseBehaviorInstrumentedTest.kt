package com.david0926.foodinfo

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import com.airbnb.lottie.LottieAnimationView
import com.david0926.foodinfo.data.model.Food
import com.david0926.foodinfo.ui.food.FoodActivity
import com.david0926.foodinfo.ui.main.MainActivity
import com.david0926.foodinfo.ui.common.clearFailedLottie
import com.david0926.foodinfo.ui.onboard.OnboardActivity
import com.david0926.foodinfo.util.DataStoreUtil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseBehaviorInstrumentedTest {
    private val activityClasses = listOf(
        MainActivity::class.java,
        OnboardActivity::class.java,
        FoodActivity::class.java,
    )

    @Test
    fun manifestActivities_allowUnrestrictedOrientation() {
        // Given every activity shipped by the application
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        // When their merged manifest declarations are inspected
        val orientations = activityClasses.map { activityClass ->
            context.packageManager.getActivityInfo(
                ComponentName(context, activityClass),
                0,
            ).screenOrientation
        }

        // Then Android can choose an orientation for every window
        assertEquals(
            List(activityClasses.size) { ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED },
            orientations,
        )
    }

    @Test
    fun mainActivity_appliesCombinedInsetsOnce() {
        // Given the main screen can launch without opening onboarding over it
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { DataStoreUtil(context).afterFirstLaunch(context) }

        // When combined system-bar and display-cutout insets are dispatched twice
        assertCombinedInsets(ActivityScenario.launch(MainActivity::class.java))
    }

    @Test
    fun onboardActivity_appliesCombinedInsetsOnce() {
        // Given the onboarding screen is launched
        val scenario = ActivityScenario.launch(OnboardActivity::class.java)

        // When combined system-bar and display-cutout insets are dispatched twice
        assertCombinedInsets(scenario)
    }

    @Test
    fun foodActivity_appliesCombinedInsetsOnce() {
        // Given the food screen is launched with its required model
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val food = Food(
            manufacture = "Manufacturer",
            rnum = "1",
            prdkind = "Kind",
            productGb = "Product",
            rawmtrl = "Ingredients",
            imgurl1 = "",
            imgurl2 = "",
            prdlstReportNo = "Report",
            prdkindstate = "State",
            allergy = "None",
            prdlstNm = "Food",
        )
        val intent = Intent(context, FoodActivity::class.java).putExtra("food", food)

        // When combined system-bar and display-cutout insets are dispatched twice
        assertCombinedInsets(ActivityScenario.launch<FoodActivity>(intent))
    }

    @Test
    fun onboardActivity_appliesDisplayCutoutInsets() {
        // Given display-cutout insets without system-bar insets
        val insets = WindowInsetsCompat.Builder()
            .setInsets(
                WindowInsetsCompat.Type.displayCutout(),
                Insets.of(6, 10, 14, 18),
            )
            .build()

        // When cutout insets are dispatched twice
        assertInsets(
            ActivityScenario.launch(OnboardActivity::class.java),
            insets,
            Insets.of(6, 10, 14, 18),
        )
    }

    @Test
    fun onboardActivity_preservesLastPageAndControlsAcrossRotation() {
        // Given the user has advanced to the final onboarding page
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(OnboardActivity::class.java)

        try {
            scenario.onActivity { activity ->
                activity.findViewById<ViewPager2>(R.id.vp_onboard)
                    .setCurrentItem(2, false)
            }
            instrumentation.waitForIdleSync()

            // When Android recreates the activity for a real orientation change
            scenario.onActivity { activity ->
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            instrumentation.waitForIdleSync()

            // Then the pager and page-dependent controls remain synchronized
            scenario.onActivity { activity ->
                assertEquals(
                    Configuration.ORIENTATION_LANDSCAPE,
                    activity.resources.configuration.orientation,
                )
                assertEquals(
                    2,
                    activity.findViewById<ViewPager2>(R.id.vp_onboard).currentItem,
                )
                assertEquals(
                    View.INVISIBLE,
                    activity.findViewById<View>(R.id.bt_onboard_skip).visibility,
                )
                assertEquals(
                    View.VISIBLE,
                    activity.findViewById<View>(R.id.bt_onboard_finish).visibility,
                )
                assertEquals(
                    View.GONE,
                    activity.findViewById<View>(R.id.tl_onboard_indicator).visibility,
                )
            }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun lottieFailure_clearsStaleDrawable() {
        // Given a Lottie view still shows content from an earlier successful load
        val scenario = ActivityScenario.launch(OnboardActivity::class.java)

        try {
            scenario.onActivity { activity ->
                val view = LottieAnimationView(activity)
                view.setImageDrawable(ColorDrawable(Color.RED))
                assertNotNull(view.drawable)

                // When the remote animation load fails
                clearFailedLottie(view)

                // Then stale content is removed instead of crashing the activity
                assertNull(view.drawable)
            }
        } finally {
            scenario.close()
        }
    }

    private fun <A : Activity> assertCombinedInsets(scenario: ActivityScenario<A>) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(
                WindowInsetsCompat.Type.systemBars(),
                Insets.of(4, 8, 16, 32),
            )
            .setInsets(
                WindowInsetsCompat.Type.displayCutout(),
                Insets.of(20, 2, 3, 12),
            )
            .build()
        assertInsets(scenario, insets, Insets.of(20, 8, 16, 32))
    }

    private fun <A : Activity> assertInsets(
        scenario: ActivityScenario<A>,
        insets: WindowInsetsCompat,
        expected: Insets,
    ) {
        try {
            scenario.onActivity { activity ->
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                val root = content.getChildAt(0)
                ViewCompat.dispatchApplyWindowInsets(root, insets)
                ViewCompat.dispatchApplyWindowInsets(root, insets)

                assertEquals(expected.left, root.paddingLeft)
                assertEquals(expected.top, root.paddingTop)
                assertEquals(expected.right, root.paddingRight)
                assertEquals(expected.bottom, root.paddingBottom)
            }
        } finally {
            scenario.close()
        }
    }
}
