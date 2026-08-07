package com.david0926.foodinfo

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.david0926.foodinfo.data.model.Food
import com.david0926.foodinfo.ui.food.FoodActivity
import com.david0926.foodinfo.ui.main.MainActivity
import com.david0926.foodinfo.ui.onboard.OnboardActivity
import com.david0926.foodinfo.util.DataStoreUtil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
