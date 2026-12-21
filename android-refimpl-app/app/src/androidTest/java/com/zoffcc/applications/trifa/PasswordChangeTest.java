package com.zoffcc.applications.trifa;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.WindowManager;

import org.junit.Assert;
import org.junit.FixMethodOrder;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.UUID;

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
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static androidx.test.runner.lifecycle.Stage.RESUMED;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_my_toxid;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;
import static com.zoffcc.applications.trifa.TrifaToxService.vfs;

/**
 * Changes the password protection 3 times and checks that no data is lost:
 * <ol>
 * <li>step1: first start, "skip" (random key)</li>
 * <li>step2: random key -> password PASSWORD_FIRST</li>
 * <li>step3: password -> random key (first a wrong password, then the right one)</li>
 * <li>step4: random key -> password PASSWORD_SECOND</li>
 * <li>step5: a normal start with PASSWORD_SECOND</li>
 * </ol>
 * IMPORTANT: every step must run in its OWN test run (a fresh app process),
 * one after the other, without removing the app in between. The change
 * screen only works in a fresh process (the app itself restarts with
 * System.exit() for it, which would also end this test). So each step only
 * stores the change request, and the next run starts the app again:
 * <pre>
 * ./gradlew app:connectedAndroidTest \
 *   -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.zoffcc.applications.trifa.PasswordChangeTest#step1_first_start_skip
 * (then the same with step2_..., step3_..., step4_..., step5_...)
 * </pre>
 * Checked after every change: the tox ID is the same (tox profile), a marker
 * row in the database is the same, and a marker file in the encrypted file
 * storage (VFS) is the same.
 */
@RunWith(AndroidJUnit4.class)
@LargeTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class PasswordChangeTest
{
    // wait before a screenshot, so the screen shows the latest change
    private static final long SCREENSHOT_SETTLE_MS = 800;

    private static final String TAG = "TEST020";

    // ASCII only, longer than the minimum password length (7)
    private static final String PASSWORD_FIRST = "First-Test-Pw-77";
    private static final String PASSWORD_SECOND = "Second-Test-Pw-88";
    // shorter than PASSWORD_FIRST on purpose: the screenshot after typing the right password
    // then shows a different number of dots, the error text stays until the button is pressed
    private static final String PASSWORD_WRONG = "Wrong-Pw-9";
    private static final String PASSWORD_MISMATCH = "Not-The-Same-Pw-11";

    // how long to wait (in seconds)
    private static final int APP_START_TIMEOUT_SECONDS = 120;
    private static final int APP_READY_TIMEOUT_SECONDS = 180;
    private static final int CHANGE_TIMEOUT_SECONDS = 600;
    private static final int ERROR_TEXT_TIMEOUT_SECONDS = 120;
    private static final long POLL_INTERVAL_MS = 500;
    private static final long MS_PER_SECOND = 1000;

    // the screens, as getClass().getSimpleName() gives them.
    // NOT getLocalClassName(): the app id (com.zoffcc.applications.trifama) is not
    // the java package (com.zoffcc.applications.trifa), so that gives the full name.
    private static final String SCREEN_SET_PASSWORD = "SetPasswordActivity";
    private static final String SCREEN_CHECK_PASSWORD = "CheckPasswordActivity";
    private static final String SCREEN_PASSWORD_CHANGE = "PasswordChangeActivity";
    private static final String SCREEN_MAIN = "MainActivity";

    // the markers that must survive every change
    private static final String MARKER_DB_KEY = "PW_CHANGE_TEST_MARKER";
    private static final String MARKER_VFS_FILE = "/pw_change_test_marker.txt";
    // the expected values are kept here between the test runs (only used by this test)
    private static final String TEST_PREFS_NAME = "trifa_pw_change_test";
    private static final String TEST_PREF_TOXID = "toxid";
    private static final String TEST_PREF_MARKER = "marker";

    @Rule
    public ActivityScenarioRule<StartMainActivityWrapper> rule = new ActivityScenarioRule<>(
            StartMainActivityWrapper.class);
    @Rule
    public GrantPermissionRule grantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA,
                                                                               Manifest.permission.RECORD_AUDIO,
                                                                               Manifest.permission.WRITE_EXTERNAL_STORAGE);

    private Activity currentActivity = null;

    // ======================== the steps ========================

    @Test
    public void step1_first_start_skip() throws Exception
    {
        Log.i(TAG, "step1_first_start_skip");
        no_window_security();

        wait_for_screen(SCREEN_SET_PASSWORD, APP_START_TIMEOUT_SECONDS);
        screenshot("pw_s1_001_first_start");
        onView(withId(R.id.skip_button)).perform(click());

        wait_until_app_ready();
        screenshot("pw_s1_002_main_skip");
        Assert.assertFalse("step1: must be in random key mode", PasswordChangeState.is_password_mode(context()));

        create_markers();
        request_change();
    }

    @Test
    public void step2_set_password() throws Exception
    {
        Log.i(TAG, "step2_set_password");
        no_window_security();

        wait_for_screen(SCREEN_PASSWORD_CHANGE, APP_START_TIMEOUT_SECONDS);
        allow_screenshots();
        screenshot("pw_s2_001_set_form");

        // two different passwords: nothing may start, the form stays
        type_password(R.id.pw_field_1, PASSWORD_FIRST);
        type_password(R.id.pw_field_2, PASSWORD_MISMATCH);
        onView(withId(R.id.pw_button_primary)).perform(click());
        wait_(1);
        screenshot("pw_s2_002_mismatch");
        Assert.assertEquals("step2: a mismatch must not start the change", SCREEN_PASSWORD_CHANGE,
                            current_screen());

        type_password(R.id.pw_field_1, PASSWORD_FIRST);
        type_password(R.id.pw_field_2, PASSWORD_FIRST);
        screenshot("pw_s2_003_filled");
        onView(withId(R.id.pw_button_primary)).perform(click());

        wait_for_change_to_finish("pw_s2_004_progress");
        wait_until_app_ready();
        screenshot("pw_s2_005_main_password");
        Assert.assertTrue("step2: must be in password mode", PasswordChangeState.is_password_mode(context()));

        check_markers("step2");
        request_change();
    }

    @Test
    public void step3_remove_password() throws Exception
    {
        Log.i(TAG, "step3_remove_password");
        no_window_security();

        wait_for_screen(SCREEN_PASSWORD_CHANGE, APP_START_TIMEOUT_SECONDS);
        allow_screenshots();
        screenshot("pw_s3_001_remove_form");

        // a wrong password: the change must not happen, an error must show
        type_password(R.id.pw_field_1, PASSWORD_WRONG);
        onView(withId(R.id.pw_button_primary)).perform(click());
        wait_for_error_text();
        screenshot("pw_s3_002_wrong_password");
        Assert.assertEquals("step3: a wrong password must not finish the change", SCREEN_PASSWORD_CHANGE,
                            current_screen());

        type_password(R.id.pw_field_1, PASSWORD_FIRST);
        screenshot("pw_s3_003_filled");
        onView(withId(R.id.pw_button_primary)).perform(click());

        wait_for_change_to_finish("pw_s3_004_progress");
        wait_until_app_ready();
        screenshot("pw_s3_005_main_skip");
        Assert.assertFalse("step3: must be in random key mode", PasswordChangeState.is_password_mode(context()));

        check_markers("step3");
        request_change();
    }

    @Test
    public void step4_set_password_again() throws Exception
    {
        Log.i(TAG, "step4_set_password_again");
        no_window_security();

        wait_for_screen(SCREEN_PASSWORD_CHANGE, APP_START_TIMEOUT_SECONDS);
        allow_screenshots();
        screenshot("pw_s4_001_set_form");

        type_password(R.id.pw_field_1, PASSWORD_SECOND);
        type_password(R.id.pw_field_2, PASSWORD_SECOND);
        screenshot("pw_s4_002_filled");
        onView(withId(R.id.pw_button_primary)).perform(click());

        wait_for_change_to_finish("pw_s4_003_progress");
        wait_until_app_ready();
        screenshot("pw_s4_004_main_password");
        Assert.assertTrue("step4: must be in password mode", PasswordChangeState.is_password_mode(context()));

        check_markers("step4");
        // the last change: save the tox profile, but ask for no new change
        HelperGeneric.update_savedata_file_wrapper();
    }

    @Test
    public void step5_restart_with_password() throws Exception
    {
        Log.i(TAG, "step5_restart_with_password");
        no_window_security();

        // a normal start: the app must ask for the new password
        wait_for_screen(SCREEN_CHECK_PASSWORD, APP_START_TIMEOUT_SECONDS);
        screenshot("pw_s5_001_enter_password");
        onView(withId(R.id.password_1_c)).perform(replaceText(PASSWORD_SECOND));
        Espresso.closeSoftKeyboard();
        onView(withId(R.id.set_button_2)).perform(click());

        wait_until_app_ready();
        screenshot("pw_s5_002_main");
        Assert.assertTrue("step5: must be in password mode", PasswordChangeState.is_password_mode(context()));

        check_markers("step5");
    }

    // ======================== waiting ========================

    /** Waits until the given screen is in front, fails the test after the timeout. */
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

    /**
     * Waits until the main screen is in front and tox, the database and the
     * file storage are open. Closes the "battery optimisations" dialog if it shows.
     */
    private void wait_until_app_ready()
    {
        wait_for_screen(SCREEN_MAIN, APP_READY_TIMEOUT_SECONDS);
        dismiss_optional_dialog();
        allow_screenshots();

        final long end_ms = SystemClock.uptimeMillis() + (APP_READY_TIMEOUT_SECONDS * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            if (is_app_ready())
            {
                Log.i(TAG, "wait_until_app_ready:ready");
                // give the screen a moment to draw everything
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

    /**
     * After the button was pressed: the change runs, then the main screen opens.
     * Takes one screenshot of the progress screen while it runs.
     */
    private void wait_for_change_to_finish(String progress_screenshot_name)
    {
        wait_(1);
        if (SCREEN_PASSWORD_CHANGE.equals(current_screen()))
        {
            screenshot(progress_screenshot_name);
        }
        wait_for_screen(SCREEN_MAIN, CHANGE_TIMEOUT_SECONDS);
    }

    /** Waits until the error text of the change screen shows (e.g. "wrong password"). */
    private void wait_for_error_text()
    {
        final long end_ms = SystemClock.uptimeMillis() + (ERROR_TEXT_TIMEOUT_SECONDS * MS_PER_SECOND);
        while (SystemClock.uptimeMillis() < end_ms)
        {
            try
            {
                onView(withId(R.id.pw_error)).check(matches(isDisplayed()));
                Log.i(TAG, "wait_for_error_text:showing");
                return;
            }
            catch (Throwable t)
            {
                // not yet (the check of the password runs in the background)
            }
            SystemClock.sleep(POLL_INTERVAL_MS);
        }
        Assert.fail("the error text did not show");
    }

    // ======================== the markers ========================

    /** Step 1: writes the markers and remembers them (and the tox ID) for the next steps. */
    private void create_markers() throws Exception
    {
        final String marker = "pw-change-test-" + UUID.randomUUID().toString();
        HelperGeneric.set_g_opts(MARKER_DB_KEY, marker);
        write_vfs_text(MARKER_VFS_FILE, marker);

        // read both back right away: if this fails, the test itself is broken
        Assert.assertEquals("db marker not written", marker, HelperGeneric.get_g_opts(MARKER_DB_KEY));
        Assert.assertEquals("vfs marker not written", marker, read_vfs_text(MARKER_VFS_FILE));

        final SharedPreferences prefs = context().getSharedPreferences(TEST_PREFS_NAME, Context.MODE_PRIVATE);
        final boolean saved = prefs.edit().
                putString(TEST_PREF_TOXID, global_my_toxid).
                putString(TEST_PREF_MARKER, marker).
                commit();
        Assert.assertTrue("could not save the expected values", saved);
        Log.i(TAG, "create_markers:done");
    }

    /** Steps 2 to 5: the tox ID and both markers must be the same as in step 1. */
    private void check_markers(String step) throws Exception
    {
        final SharedPreferences prefs = context().getSharedPreferences(TEST_PREFS_NAME, Context.MODE_PRIVATE);
        final String expected_toxid = prefs.getString(TEST_PREF_TOXID, "");
        final String expected_marker = prefs.getString(TEST_PREF_MARKER, "");
        Assert.assertTrue(step + ": no expected values, did step1 run before?",
                          (expected_toxid.length() > 0) && (expected_marker.length() > 0));

        Assert.assertEquals(step + ": tox ID changed (tox profile lost?)", expected_toxid, global_my_toxid);
        Assert.assertEquals(step + ": database marker lost", expected_marker, HelperGeneric.get_g_opts(MARKER_DB_KEY));
        Assert.assertEquals(step + ": file storage marker lost", expected_marker, read_vfs_text(MARKER_VFS_FILE));
        Log.i(TAG, "check_markers:" + step + ":OK");
    }

    private static void write_vfs_text(String path, String text) throws Exception
    {
        info.guardianproject.iocipher.FileOutputStream out = null;
        try
        {
            out = new info.guardianproject.iocipher.FileOutputStream(new info.guardianproject.iocipher.File(path));
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        finally
        {
            if (out != null)
            {
                out.close();
            }
        }
    }

    private static String read_vfs_text(String path) throws Exception
    {
        info.guardianproject.iocipher.FileInputStream in = null;
        try
        {
            in = new info.guardianproject.iocipher.FileInputStream(new info.guardianproject.iocipher.File(path));
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            final byte[] buffer = new byte[1024];
            int count = in.read(buffer);
            while (count > 0)
            {
                bytes.write(buffer, 0, count);
                count = in.read(buffer);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
        finally
        {
            if (in != null)
            {
                in.close();
            }
        }
    }

    // ======================== the change request ========================

    /**
     * Asks for a change of the password protection, like the entry in the
     * settings does. The settings entry would also restart the app with
     * System.exit(), which would end this test. So here only the request is
     * stored; the next test run (a fresh process) shows the change screen.
     * The tox profile is saved first, so nothing is lost when the process ends.
     */
    private void request_change() throws Exception
    {
        HelperGeneric.update_savedata_file_wrapper();
        PasswordChangeState.set_request(context());
        Assert.assertTrue("change request not stored", PasswordChangeState.is_request_pending(context()));
        Log.i(TAG, "request_change:stored");
    }

    // ======================== small helpers ========================

    private static Context context()
    {
        return getInstrumentation().getTargetContext();
    }

    private static void type_password(int field_id, String password)
    {
        onView(withId(field_id)).perform(replaceText(password));
        Espresso.closeSoftKeyboard();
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
    }

    /** No FLAG_SECURE on the main screens, so that screenshots work (like the other tests). */
    private static void no_window_security()
    {
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context());
        settings.edit().putBoolean("window_security", false).commit();
        PREF__window_security = false;
    }

    /**
     * The password screens always set FLAG_SECURE (no screenshots). Only for
     * this test it is removed again, so the screens can be captured. The
     * password fields only show dots anyway.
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
            wait_(1);
        }
        catch (Exception e)
        {
            Log.i(TAG, "allow_screenshots:EE:" + e.getMessage());
        }
    }

    /** The name of the screen in front, or "" if none. */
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
