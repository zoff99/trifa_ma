package com.zoffcc.applications.trifa;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import org.junit.Assert;
import org.junit.FixMethodOrder;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.util.Arrays;
import java.util.Collection;
import java.util.Random;

import androidx.test.runner.screenshot.Screenshot;
import androidx.test.espresso.Espresso;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.rule.GrantPermissionRule;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;

import static androidx.test.core.graphics.BitmapStorage.writeToTestStorage;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static androidx.test.runner.lifecycle.Stage.RESUMED;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_my_toxid;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;
import static com.zoffcc.applications.trifa.TrifaToxService.vfs;

/**
 * Compacts the encrypted storage, with screenshots of every screen.
 * The compact runs at the NEXT app start (the app restarts for it), so
 * this test has two steps, and each step must run in its OWN test run
 * (a fresh app process), one after the other, without removing the app:
 * <ol>
 * <li>step1: start the app ("skip" on the first start), write FILE_COUNT
 * test files into the encrypted storage, delete every second one (so there
 * is space to free), storage browser, menu, compact screen with the
 * numbers. Then the compact request is stored (the button would restart
 * the app with System.exit(), which would end this test).</li>
 * <li>step2: the fresh start opens the compact screen first: the steps,
 * the result. Checks: the storage file got smaller, the request is gone,
 * "Start TRIfA" opens the app, every kept file still has the same bytes.</li>
 * </ol>
 * Run it with:
 * <pre>
 * ./gradlew app:connectedAndroidTest \
 *   -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.zoffcc.applications.trifa.VfsCompactTest#step1_ask_for_compact
 * (then the same with step2_compact_at_start)
 * </pre>
 */
@RunWith(AndroidJUnit4.class)
@LargeTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class VfsCompactTest
{
    // wait before a screenshot, so the screen shows the latest change
    private static final long SCREENSHOT_SETTLE_MS = 800;

    private static final String TAG = "TEST021";

    // the test files: FILE_COUNT files of FILE_SIZE_BYTES, every second one is deleted again
    private static final String TEST_DIR = "/compact_test";
    private static final int FILE_COUNT = 30;
    private static final int FILE_SIZE_BYTES = 4 * 1024 * 1024;
    private static final int WRITE_CHUNK_BYTES = 64 * 1024;

    // how long to wait (in seconds)
    private static final int APP_START_TIMEOUT_SECONDS = 120;
    private static final int APP_READY_TIMEOUT_SECONDS = 180;
    private static final int SCREEN_TIMEOUT_SECONDS = 60;
    private static final int NUMBERS_TIMEOUT_SECONDS = 60;
    private static final int RUNNING_TIMEOUT_SECONDS = 15;
    private static final int COMPACT_TIMEOUT_SECONDS = 600;
    private static final long POLL_INTERVAL_MS = 200;
    private static final long MS_PER_SECOND = 1000;

    // the screens, as getClass().getSimpleName() gives them.
    // NOT getLocalClassName(): the app id (com.zoffcc.applications.trifama) is not
    // the java package (com.zoffcc.applications.trifa), so that gives the full name.
    private static final String SCREEN_SET_PASSWORD = "SetPasswordActivity";
    private static final String SCREEN_MAIN = "MainActivity";
    private static final String SCREEN_BROWSER = "VfsBrowserActivity";
    private static final String SCREEN_COMPACT = "VfsCompactActivity";

    // shown on the compact screen while the numbers are still being read
    private static final String VALUE_LOADING = "...";

    @Rule
    public ActivityScenarioRule<StartMainActivityWrapper> rule = new ActivityScenarioRule<>(
            StartMainActivityWrapper.class);
    @Rule
    public GrantPermissionRule grantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA,
                                                                               Manifest.permission.RECORD_AUDIO,
                                                                               Manifest.permission.WRITE_EXTERNAL_STORAGE);

    private Activity currentActivity = null;

    @Test
    public void step1_ask_for_compact() throws Exception
    {
        Log.i(TAG, "step1_ask_for_compact");
        no_window_security();

        // ---- start the app ----
        wait_for_one_of_screens(APP_START_TIMEOUT_SECONDS);
        if (SCREEN_SET_PASSWORD.equals(current_screen()))
        {
            onView(withId(R.id.skip_button)).perform(click());
        }
        wait_until_app_ready();

        // ---- test files: write, then delete every second one ----
        write_test_files();
        delete_every_second_file();

        // ---- storage browser and its menu ----
        final Intent intent = new Intent(context(), VfsBrowserActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getInstrumentation().startActivitySync(intent);
        wait_for_screen(SCREEN_BROWSER, SCREEN_TIMEOUT_SECONDS);
        wait_(3);
        screenshot("compact_001_browser");

        onView(withId(R.id.vfs_more_btn)).perform(click());
        wait_(1);
        screenshot("compact_002_menu");
        onView(withText(R.string.vfs_menu_compact)).inRoot(isPlatformPopup()).perform(click());

        // ---- compact screen: the numbers ----
        wait_for_screen(SCREEN_COMPACT, SCREEN_TIMEOUT_SECONDS);
        wait_for_numbers();
        screenshot("compact_003_start");

        // "Restart and compact" would end this test (System.exit()), so only the
        // request is stored here, like the button does. The next test run is the
        // fresh start, and the compact screen comes first there.
        HelperGeneric.update_savedata_file_wrapper();
        VfsCompactor.set_request(context());
        Assert.assertTrue("compact request not stored", VfsCompactor.is_request_pending(context()));
        Log.i(TAG, "step1_ask_for_compact:OK");
    }

    @Test
    public void step2_compact_at_start() throws Exception
    {
        Log.i(TAG, "step2_compact_at_start");
        no_window_security();

        // ---- the fresh start opens the compact screen first ("skip" mode: no password) ----
        wait_for_screen(SCREEN_COMPACT, APP_START_TIMEOUT_SECONDS);
        allow_screenshots();
        // a small storage can be done before the test sees the steps: then no screenshot of them
        wait_for_one_of_titles(R.string.vfs_compact_running_title, R.string.vfs_compact_done_title,
                               RUNNING_TIMEOUT_SECONDS);
        if (context().getString(R.string.vfs_compact_running_title).equals(view_text(R.id.vfs_compact_title)))
        {
            screenshot("compact_004_running");
        }

        // ---- the result ----
        wait_for_title(R.string.vfs_compact_done_title, COMPACT_TIMEOUT_SECONDS);
        wait_(1);
        screenshot("compact_005_done");

        final VfsCompactor.Status s = VfsCompactor.get_status();
        Log.i(TAG, "result:before=" + s.bytes_before + " after=" + s.bytes_after);
        Assert.assertEquals("compact did not end with DONE", VfsCompactor.STATE_DONE, s.state);
        Assert.assertTrue("the storage file did not get smaller", s.bytes_after < s.bytes_before);
        Assert.assertFalse("the compact request is still there", VfsCompactor.is_request_pending(context()));

        // ---- "Start TRIfA": the app starts normally ----
        onView(withId(R.id.vfs_compact_button_primary)).perform(scrollTo(), click());
        wait_until_app_ready();
        check_kept_files();

        // ---- the storage browser after the compact ----
        final Intent intent = new Intent(context(), VfsBrowserActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getInstrumentation().startActivitySync(intent);
        wait_for_screen(SCREEN_BROWSER, SCREEN_TIMEOUT_SECONDS);
        wait_(3);
        screenshot("compact_006_browser_after");

        delete_kept_files();
        Log.i(TAG, "step2_compact_at_start:OK");
    }

    // ======================== the test files ========================

    private static String file_path(int index)
    {
        return TEST_DIR + "/file_" + index + ".bin";
    }

    /** The bytes of file "index": always the same for the same index. */
    private static byte[] file_bytes(int index)
    {
        final byte[] data = new byte[FILE_SIZE_BYTES];
        new Random(index).nextBytes(data);
        return data;
    }

    private static void write_test_files() throws Exception
    {
        new info.guardianproject.iocipher.File(TEST_DIR).mkdirs();
        for (int i = 0; i < FILE_COUNT; i++)
        {
            final byte[] data = file_bytes(i);
            info.guardianproject.iocipher.FileOutputStream out = null;
            try
            {
                out = new info.guardianproject.iocipher.FileOutputStream(
                        new info.guardianproject.iocipher.File(file_path(i)));
                int pos = 0;
                while (pos < data.length)
                {
                    final int count = Math.min(WRITE_CHUNK_BYTES, data.length - pos);
                    out.write(data, pos, count);
                    pos = pos + count;
                }
            }
            finally
            {
                if (out != null)
                {
                    out.close();
                }
            }
        }
        Log.i(TAG, "write_test_files:" + FILE_COUNT + " files written");
    }

    private static void delete_every_second_file()
    {
        for (int i = 0; i < FILE_COUNT; i = i + 2)
        {
            Assert.assertTrue("could not delete " + file_path(i),
                              new info.guardianproject.iocipher.File(file_path(i)).delete());
        }
        Log.i(TAG, "delete_every_second_file:done");
    }

    /** At the end: remove the rest of the test files again. */
    private static void delete_kept_files()
    {
        for (int i = 1; i < FILE_COUNT; i = i + 2)
        {
            new info.guardianproject.iocipher.File(file_path(i)).delete();
        }
        new info.guardianproject.iocipher.File(TEST_DIR).delete();
        Log.i(TAG, "delete_kept_files:done");
    }

    /** Every file that was kept must still have exactly the same bytes. */
    private static void check_kept_files() throws Exception
    {
        for (int i = 1; i < FILE_COUNT; i = i + 2)
        {
            final byte[] expected = file_bytes(i);
            final byte[] actual = new byte[FILE_SIZE_BYTES];
            info.guardianproject.iocipher.FileInputStream in = null;
            int pos = 0;
            try
            {
                in = new info.guardianproject.iocipher.FileInputStream(
                        new info.guardianproject.iocipher.File(file_path(i)));
                int count = in.read(actual, pos, actual.length - pos);
                while ((count > 0) && (pos + count < actual.length))
                {
                    pos = pos + count;
                    count = in.read(actual, pos, actual.length - pos);
                }
                if (count > 0)
                {
                    pos = pos + count;
                }
                // nothing may follow the expected bytes
                Assert.assertEquals("file is longer than written: " + file_path(i), -1, in.read());
            }
            finally
            {
                if (in != null)
                {
                    in.close();
                }
            }
            Assert.assertEquals("file is shorter than written: " + file_path(i), FILE_SIZE_BYTES, pos);
            Assert.assertTrue("file bytes changed: " + file_path(i), Arrays.equals(expected, actual));
        }
        Log.i(TAG, "check_kept_files:OK");
    }

    // ======================== waiting ========================

    /** Waits for the first screen after the start (set password, or the main screen). */
    private void wait_for_one_of_screens(int timeout_seconds)
    {
        final long end_ms = SystemClock.uptimeMillis() + (timeout_seconds * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            final String screen = current_screen();
            if (SCREEN_SET_PASSWORD.equals(screen) || SCREEN_MAIN.equals(screen))
            {
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("app did not start (showing: " + current_screen() + ")");
    }

    private void wait_for_screen(String screen_name, int timeout_seconds)
    {
        final long end_ms = SystemClock.uptimeMillis() + (timeout_seconds * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            if (screen_name.equals(current_screen()))
            {
                Log.i(TAG, "wait_for_screen:showing:" + screen_name);
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("screen did not show: " + screen_name + " (showing: " + current_screen() + ")");
    }

    private void wait_until_app_ready()
    {
        wait_for_screen(SCREEN_MAIN, APP_READY_TIMEOUT_SECONDS);
        dismiss_optional_dialog();
        final long end_ms = SystemClock.uptimeMillis() + (APP_READY_TIMEOUT_SECONDS * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            if (is_app_ready())
            {
                Log.i(TAG, "wait_until_app_ready:ready");
                wait_(2);
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("app did not get ready (tox, database or file storage not open)");
    }

    private static boolean is_app_ready()
    {
        try
        {
            return (orma != null) && (vfs != null) && vfs.isMounted() && TrifaToxService.is_tox_started &&
                   (global_my_toxid != null) && (global_my_toxid.length() > 0);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    /** Waits until the compact screen shows the first number (it is read in the background). */
    private void wait_for_numbers()
    {
        final long end_ms = SystemClock.uptimeMillis() + (NUMBERS_TIMEOUT_SECONDS * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            final String value = row_value(R.id.vfs_compact_row_1);
            if ((value.length() > 0) && (!VALUE_LOADING.equals(value)))
            {
                Log.i(TAG, "wait_for_numbers:storage file=" + value);
                wait_(1);
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("the numbers did not show");
    }

    /** Waits until the compact screen shows one of these two titles. */
    private void wait_for_one_of_titles(int title_1, int title_2, int timeout_seconds)
    {
        final String wanted_1 = context().getString(title_1);
        final String wanted_2 = context().getString(title_2);
        final long end_ms = SystemClock.uptimeMillis() + (timeout_seconds * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            final String shown = view_text(R.id.vfs_compact_title);
            if (wanted_1.equals(shown) || wanted_2.equals(shown))
            {
                Log.i(TAG, "wait_for_one_of_titles:showing:" + shown);
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("none of the titles showed (showing: " + view_text(R.id.vfs_compact_title) + ")");
    }

    /**
     * The compact screen at the app start sets FLAG_SECURE (a password can be
     * typed there). Only for this test it is removed again, so the screen can
     * be captured. Nothing secret is shown in "skip" mode.
     */
    private void allow_screenshots()
    {
        try
        {
            final Activity activity = getActivityInstance();
            if (activity == null)
            {
                return;
            }
            getInstrumentation().runOnMainSync(new Runnable()
            {
                @Override
                public void run()
                {
                    activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "allow_screenshots:EE:" + e.getMessage());
        }
    }

    /** Waits until the compact screen shows this title. */
    private void wait_for_title(int title_string, int timeout_seconds)
    {
        final String wanted = context().getString(title_string);
        final long end_ms = SystemClock.uptimeMillis() + (timeout_seconds * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            if (wanted.equals(view_text(R.id.vfs_compact_title)))
            {
                Log.i(TAG, "wait_for_title:showing:" + wanted);
                return;
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("title did not show: " + wanted + " (showing: " + view_text(R.id.vfs_compact_title) + ")");
    }

    // ======================== small helpers ========================

    private static Context context()
    {
        return getInstrumentation().getTargetContext();
    }

    /** The text of a TextView of the screen in front, or "" if it is not there. */
    private String view_text(final int view_id)
    {
        return text_in(view_id, 0);
    }

    /** The value of one number row (rows are included layouts with the same inner ids). */
    private String row_value(final int row_id)
    {
        return text_in(row_id, R.id.vfs_compact_row_value);
    }

    private String text_in(final int view_id, final int inner_id)
    {
        final String[] result = {""};
        final Activity activity = getActivityInstance();
        if (activity == null)
        {
            return "";
        }
        getInstrumentation().runOnMainSync(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    View v = activity.findViewById(view_id);
                    if ((v != null) && (inner_id != 0))
                    {
                        v = v.findViewById(inner_id);
                    }
                    if (v instanceof TextView)
                    {
                        result[0] = ((TextView) v).getText().toString();
                    }
                }
                catch (Exception e)
                {
                    Log.i(TAG, "text_in:EE:" + e.getMessage());
                }
            }
        });
        return result[0];
    }

    /** Clicks "NO" on the dialog that asks to disable battery optimisations, if it shows. */
    private static void dismiss_optional_dialog()
    {
        try
        {
            onView(withId(android.R.id.button2)).inRoot(isDialog()).check(matches(isDisplayed())).perform(click());
            Log.i(TAG, "dismiss_optional_dialog:clicked NO");
        }
        catch (Throwable t)
        {
            Log.i(TAG, "dismiss_optional_dialog:no dialog, that is ok");
        }
        Espresso.closeSoftKeyboard();
    }

    /** No FLAG_SECURE on the main screens, so that screenshots work (like the other tests). */
    private static void no_window_security()
    {
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context());
        settings.edit().putBoolean("window_security", false).commit();
        PREF__window_security = false;
    }

    private String current_screen()
    {
        try
        {
            final Activity activity = getActivityInstance();
            if (activity != null)
            {
                return activity.getClass().getSimpleName();
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "current_screen:EE:" + e.getMessage());
        }
        return "";
    }

    private Activity getActivityInstance()
    {
        currentActivity = null;
        getInstrumentation().runOnMainSync(new Runnable()
        {
            public void run()
            {
                final Collection<Activity> resumed = ActivityLifecycleMonitorRegistry.getInstance().
                        getActivitiesInStage(RESUMED);
                if (resumed.iterator().hasNext())
                {
                    currentActivity = resumed.iterator().next();
                }
            }
        });
        return currentActivity;
    }

    private static void screenshot(final String name)
    {
        try
        {
            // the whole display, like the design screenshots. capturing only the view root
            // goes wrong while a popup menu is open: it copies the wrong part of the screen.
            // the whole display shows only what is already drawn. after typing or a click
            // the new frame may not be on the screen yet, so give it a moment first.
            getInstrumentation().waitForIdleSync();
            Thread.sleep(SCREENSHOT_SETTLE_MS);
            writeToTestStorage(Screenshot.capture().getBitmap(), "test_" + name);
            Log.i(TAG, "capture screenshot: " + "test_" + name + ".png");
        }
        catch (Exception e)
        {
            Log.i(TAG, "ERROR on capturing screenshot: " + "test_" + name + ".png" + " E:" + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void wait_(final long seconds)
    {
        Log.i(TAG, "sleeping " + seconds + " seconds");
        SystemClock.sleep(seconds * MS_PER_SECOND);
        Log.i(TAG, "sleeping ended");
    }
}
