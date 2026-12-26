package com.zoffcc.applications.trifa;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.hamcrest.BaseMatcher;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;

import androidx.appcompat.app.AppCompatDelegate;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.ViewInteraction;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.rule.GrantPermissionRule;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.screenshot.Screenshot;

import static androidx.test.InstrumentationRegistry.getTargetContext;
import static androidx.test.core.graphics.BitmapStorage.writeToTestStorage;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.openContextualActionModeOverflowMenu;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast;
import static androidx.test.espresso.action.ViewActions.swipeLeft;
import static androidx.test.espresso.action.ViewActions.swipeRight;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isRoot;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.screenshot.ViewInteractionCapture.captureToBitmap;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static androidx.test.runner.lifecycle.Stage.RESUMED;
import static com.zoffcc.applications.trifa.MainActivity.PREF__auto_accept_all_upto;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;
import static org.hamcrest.CoreMatchers.allOf;

/**
 * Screenshot tour of the new friend chat and group chat design.
 * <p>
 * This is a copy of JavaFriendTester (same startup, login and waiting for
 * the test friend), but instead of the video call it walks through the
 * chat screens and takes a screenshot of each feature: tabs, search,
 * message sheet, info sheet, select mode, the group peer panel, private
 * messages and dark mode.
 * <p>
 * Every step runs inside step(...). A step that fails is logged and the
 * test goes on with the next one, so one changed view id does not lose all
 * the other screenshots. Screenshots are named "design_NNN_what.png".
 * <p>
 * The group chat needs no second device: the test creates a private group
 * and writes a few example messages of made-up peers into the database.
 * The peer panel is filled with made-up peers too, to show all roles.
 */
@RunWith(AndroidJUnit4.class)
@LargeTest
public class JavaDesignScreenshots
{
    private static final String TAG = "TEST004";
    //
    private static final String MOCK_PASSWORD = "öWOIA>C9iq2v<q0230i2q4$&%$/S3p95ig0_92";
    @Rule
    public ActivityScenarioRule<StartMainActivityWrapper> rule = new ActivityScenarioRule<>(
            StartMainActivityWrapper.class);
    //
    @Rule
    public GrantPermissionRule grantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA,
                                                                               Manifest.permission.RECORD_AUDIO,
                                                                               Manifest.permission.WRITE_EXTERNAL_STORAGE);
    private static Activity currentActivity = null;

    @Test
    public void Test_Design_Screenshots()
    {
        Log.i(TAG, "Test_Design_Screenshots");
        ActivityScenario<StartMainActivityWrapper> scenario = rule.getScenario();

        String cur_act = getActivityInstance().getLocalClassName();
        Log.i(TAG, "ACT:" + cur_act);

        boolean showing_app = false;
        int app_showing_cycles = 0;
        while (!showing_app)
        {
            if (app_showing_cycles > 120)
            {
                Log.i(TAG, "App did not load (" + cur_act + ")");
                cause_error(1);
            }
            cur_act = getActivityInstance().getLocalClassName();
            if (cur_act.equals("com.zoffcc.applications.trifa.CheckPasswordActivity"))
            {
                showing_app = true;
            }
            else if (cur_act.equals("com.zoffcc.applications.trifa.SetPasswordActivity"))
            {
                showing_app = true;
            }
            else
            {
                app_showing_cycles++;
            }
            wait_(1, "until app is showing");
        }

        setSharedPrefs();
        PREF__window_security = false;
        Log.i(TAG, "PREF__window_security:002=" + PREF__window_security);
        PREF__auto_accept_all_upto = true;

        screenshot("001");

        if (cur_act.equals("com.zoffcc.applications.trifa.CheckPasswordActivity"))
        {
            onView(withId(R.id.password_1_c)).perform(replaceText(MOCK_PASSWORD));
            screenshot("002a");
            onView(withId(R.id.set_button_2)).perform(click());
        }
        else if (cur_act.equals("com.zoffcc.applications.trifa.SetPasswordActivity"))
        {
            onView(withId(R.id.password_1)).perform(replaceText(MOCK_PASSWORD));
            onView(withId(R.id.password_2)).perform(replaceText(MOCK_PASSWORD));
            screenshot("002b");
            onView(withId(R.id.set_button)).perform(click());
        }
        else
        {
            cause_error(2);
        }

        Log.i(TAG, "checking for AlertDialog");

        try
        {
            onView(withId(android.R.id.button2)).check(matches(isDisplayed()));

        /*
        For an AlertDialog, the id assigned for each button is:
        POSITIVE: android.R.id.button1
        NEGATIVE: android.R.id.button2
        NEUTRAL: android.R.id.button3
        */
            // click NO on Dialog asking to disable battery optimisations for app
            onView(withId(android.R.id.button2)).inRoot(isDialog()).check(matches(isDisplayed())).perform(click());
            Log.i(TAG, "AlertDialog: \"NO\" button clicked");

        }
        catch (NoMatchingViewException e)
        {
            //view not displayed logic
            Log.i(TAG, "checking for AlertDialog:View does not show, that is ok");
        }

        boolean tox_online = false;
        int tox_online_loops = 0;
        while (!tox_online)
        {
            tox_online = MainActivity.tox_self_get_connection_status() != 0;
            if (tox_online_loops > TOX_ONLINE_MAX_SECONDS)
            {
                // do not hang until the CI timeout: take the screenshots anyway
                Log.i(TAG, "ERROR: tox did not get online, going on anyway");
                break;
            }
            tox_online_loops++;
            // HINT: wait for tox to get online
            wait_(1, "for tox to get online");
        }

        setSharedPrefs();
        PREF__window_security = false;
        Log.i(TAG, "PREF__window_security:001=" + PREF__window_security);
        PREF__auto_accept_all_upto = true;

        // HINT: after we are online give it another 5 seconds
        wait_(5);

        // HINT: we are online here ----------------------
        final String mytoxid = MainActivity.get_my_toxid();
        Log.i(TAG, "my_toxid:" + mytoxid);
        testwrite("001", mytoxid);

        long loops = 0;
        final long max_loops = 120;
        int count_friends = orma.selectFromFriendList().count();
        while (count_friends < 2)
        {
            wait_(2);
            loops++;
            if (loops > max_loops)
            {
                Log.i(TAG, "ERROR: waiting too long for friend");
                break;
            }
            count_friends = orma.selectFromFriendList().count();
        }
        Log.i(TAG, "FRIEND(S) FOUND: num friends=" + count_friends);

        wait_(WAIT_FRIEND_ONLINE_SECONDS, "for the friend to come online");

        // the battery / exact alarm question comes from onResume() of the main screen,
        // sometimes a few seconds after the login. answer "no" so it does not cover the list.
        close_overlays();
        shot("main_list");

        font_size_at_start = MainActivity.PREF__global_font_size;

        tour_main_list();
        go_to_main_list();
        tour_friend_chat();
        go_to_main_list();
        tour_group_chat();
        go_to_main_list();
        tour_share();
        go_to_main_list();
        tour_screens();
        go_to_main_list();
        tour_dark_mode();
        go_to_main_list();
        // new shots go at the end, so the numbers of the older shots stay the same
        tour_main_list_more();
        go_to_main_list();
        tour_chat_background();
        go_to_main_list();
        tour_main_sidebar();
        go_to_main_list();
        tour_technical_info();

        Log.i(TAG, "design screenshot tour finished");
    }

    // ------------------------------------------------------------------
    // constants
    // ------------------------------------------------------------------

    /** Espresso taps only views that are at least this many percent visible. */
    private static final int TAP_MIN_VISIBLE_PERCENT = 90;
    private static final int BACKGROUND_PHOTO_W = 400;
    private static final int BACKGROUND_PHOTO_H = 300;

    /** Waiting for tox to get online, at most this many seconds. */
    private static final int TOX_ONLINE_MAX_SECONDS = 300;
    /** Closing sheets, menus and dialogs after a failed step: at most this many back presses. */
    private static final int OVERLAY_CLOSE_MAX_TRIES = 4;
    /** Going back to the main list: at most this many back presses. */
    private static final int MAIN_LIST_BACK_MAX_TRIES = 6;

    /** Waiting times, in seconds. */
    private static final long WAIT_FRIEND_ONLINE_SECONDS = 12;
    private static final long WAIT_SHORT_SECONDS = 1;
    private static final long WAIT_UI_SECONDS = 2;
    /** The tab lists show sizes and totals about 1.5 s after the list (ChatTabPanel.DETAILS_DELAY_MS). */
    private static final long WAIT_TAB_DETAILS_SECONDS = 4;
    private static final long WAIT_THEME_CHANGE_SECONDS = 4;
    /** Waiting for the files of the test friend: 120 tries, 2 seconds apart. */
    private static final long FILE_WAIT_MAX_LOOPS = 120;
    private static final long FILE_WAIT_LOOP_SECONDS = 2;

    /** A photo for the share preview. It does not need to exist: the preview shows its name. */
    private static final String EXAMPLE_PHOTO_URI = "file:///sdcard/Pictures/holiday_2026.jpg";

    /** Screens that load a list or a chart first. */
    private static final long WAIT_SLOW_SCREEN_SECONDS = 5;

    /** The cards of the maintenance page that are shown on the technical information shot. */
    private static final int[] TECHNICAL_INFO_CARDS = {R.id.maint_card_iocipher, R.id.maint_card_sorma,
                                                       R.id.maint_card_toxav, R.id.maint_card_tox};

    /** A link for the link sheet. */
    private static final String EXAMPLE_LINK = "https://github.com/zoff99/trifa_ma";

    /** The setting "Font size" for the large font screenshot (index into the size table). */
    private static final int FONT_SIZE_LARGE = 5;

    /** The setting "Font size" when the tour started, to put it back afterwards. */
    private static int font_size_at_start = MainActivity.PREF_GLOBAL_FONT_SIZE_DEFAULT;

    /** Text typed into the search box of the main list: a letter most names contain. */
    private static final String MAIN_LIST_SEARCH_TEXT = "e";

    /** Text typed into the search box. All example messages below contain it. */
    private static final String SEARCH_WORD = "design";

    /** Name of the group the test creates. */
    private static final String TEST_GROUP_NAME = "Design Tour";
    private static final String TEST_GROUP_SELF_NAME = "Tester";

    /** Made-up group peers: public key (64 hex chars) and name. */
    private static final String PEER_ALICE_KEY = "A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1A1B2C3";
    private static final String PEER_BOB_KEY = "B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B2B24F9E07";
    private static final String PEER_CAROL_KEY = "C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C3C0FFEE";
    private static final String PEER_DAVE_KEY = "D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4D4A5E1";
    private static final String PEER_EVE_KEY = "E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E5E7E7E9";
    /** Key of the "own" row in the example peer panel. */
    private static final String PEER_SELF_KEY = "F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F6F65E1F";
    private static final String PEER_ALICE_NAME = "Alice";
    private static final String PEER_BOB_NAME = "Bob the builder of very long peer names";
    private static final String PEER_CAROL_NAME = "Carol";
    private static final String PEER_DAVE_NAME = "Dave";
    private static final String PEER_EVE_NAME = "Eve";
    /** Connection of the example peers: the three dot colors of the peer panel. */
    private static final int PEER_CONNECTION_UDP = ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value;
    private static final int PEER_CONNECTION_TCP = ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value;
    private static final int PEER_CONNECTION_NONE = ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value;

    /** Example messages are spaced one minute apart, the newest one is "now". */
    private static final long EXAMPLE_MESSAGE_STEP_MS = 60L * 1000L;
    private static final int SYNC_CONFIRMATIONS_EXAMPLE = 3;

    /** Screenshot counter, gives the files an order: design_001_..., design_002_... */
    private static int shot_number = 0;

    /** Id of the group the test created (null = creating it failed). */
    private static String test_group_id = null;

    // ------------------------------------------------------------------
    // small helpers of this tour
    // ------------------------------------------------------------------

    /** One step of the tour. Has the same shape as Runnable, but may throw. */
    private interface Step
    {
        void run() throws Exception;
    }

    /**
     * Runs one step. If it fails (view not found, ...) the error is logged
     * and the tour goes on, so the other screenshots are still taken.
     */
    private static void step(final String name, final Step step)
    {
        Log.i(TAG, "STEP: " + name);
        try
        {
            step.run();
        }
        catch (Throwable e)
        {
            Log.i(TAG, "STEP FAILED: " + name + " E:" + e.getMessage());
            e.printStackTrace();
            // a failed step may leave a sheet, menu or dialog open.
            // close it, so the next step starts on a clean screen.
            close_overlays();
        }
    }

    /** The activity that is in front right now, or null (for example while screens change). */
    private static Activity resumed_activity()
    {
        final Activity[] result = new Activity[1];
        try
        {
            getInstrumentation().runOnMainSync(new Runnable()
            {
                @Override
                public void run()
                {
                    final Collection<Activity> resumed = ActivityLifecycleMonitorRegistry.getInstance().
                            getActivitiesInStage(RESUMED);
                    if (resumed.iterator().hasNext())
                    {
                        result[0] = resumed.iterator().next();
                    }
                }
            });
        }
        catch (Throwable e)
        {
            Log.i(TAG, "resumed_activity: E:" + e.getMessage());
        }
        return result[0];
    }

    /**
     * True if nothing covers the activity. A bottom sheet, a popup menu or a dialog
     * takes the window focus away from the activity, so this is how we see them.
     */
    private static boolean activity_has_focus()
    {
        final boolean[] result = new boolean[]{true};
        try
        {
            getInstrumentation().runOnMainSync(new Runnable()
            {
                @Override
                public void run()
                {
                    final Collection<Activity> resumed = ActivityLifecycleMonitorRegistry.getInstance().
                            getActivitiesInStage(RESUMED);
                    if (resumed.iterator().hasNext())
                    {
                        result[0] = resumed.iterator().next().hasWindowFocus();
                    }
                }
            });
        }
        catch (Throwable e)
        {
            Log.i(TAG, "activity_has_focus: E:" + e.getMessage());
        }
        return result[0];
    }

    /**
     * Closes whatever covers the screen: bottom sheets, popup menus and dialogs.
     * The startup questions (battery, exact alarms) can not be closed with back,
     * so for those the "No" button is pressed.
     */
    private static void close_overlays()
    {
        for (int i = 0; i < OVERLAY_CLOSE_MAX_TRIES; i++)
        {
            try
            {
                Espresso.closeSoftKeyboard();
            }
            catch (Throwable ignored)
            {
            }
            wait_(WAIT_SHORT_SECONDS);
            if (activity_has_focus())
            {
                return;
            }
            // check twice: while a screen opens, the focus is gone for a moment too
            wait_(WAIT_SHORT_SECONDS);
            if (activity_has_focus())
            {
                return;
            }
            Log.i(TAG, "close_overlays: something covers the screen, try " + i);
            try
            {
                Espresso.pressBackUnconditionally();
            }
            catch (Throwable e)
            {
                Log.i(TAG, "close_overlays: back E:" + e.getMessage());
            }
            wait_(WAIT_SHORT_SECONDS);
            if (activity_has_focus())
            {
                return;
            }
            // still covered: a dialog that ignores back. press its "No" button.
            try
            {
                onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
                Log.i(TAG, "close_overlays: pressed No on a dialog");
            }
            catch (Throwable e)
            {
                Log.i(TAG, "close_overlays: no dialog button E:" + e.getMessage());
            }
        }
    }

    /** Goes back until the main list is in front (and nothing covers it). */
    private static void go_to_main_list()
    {
        Log.i(TAG, "go_to_main_list");
        for (int i = 0; i < MAIN_LIST_BACK_MAX_TRIES; i++)
        {
            close_overlays();
            final Activity a = resumed_activity();
            if (a instanceof MainActivity)
            {
                return;
            }
            if (a == null)
            {
                // screens are changing right now, wait and look again
                wait_(WAIT_UI_SECONDS);
                continue;
            }
            try
            {
                Espresso.pressBackUnconditionally();
            }
            catch (Throwable e)
            {
                Log.i(TAG, "go_to_main_list: back E:" + e.getMessage());
            }
            wait_(WAIT_UI_SECONDS);
        }
    }

    /** The test friend: the first friend that is not a relay. Null if there is none. */
    private static com.zoffcc.applications.sorm.FriendList test_friend()
    {
        try
        {
            final java.util.List<com.zoffcc.applications.sorm.FriendList> friends = orma.selectFromFriendList().
                    is_relayNotEq(true).
                    toList();
            if ((friends != null) && (friends.size() > 0))
            {
                return friends.get(0);
            }
        }
        catch (Throwable e)
        {
            Log.i(TAG, "test_friend: E:" + e.getMessage());
        }
        return null;
    }

    /** Opens the chat of the test friend directly, like a tap on it in the main list does. */
    private static void open_test_friend_chat()
    {
        final com.zoffcc.applications.sorm.FriendList f = test_friend();
        if (f == null)
        {
            // no friend in the database: fall back to the top row of the main list
            onView(first_visible(withId(R.id.f_name))).perform(click());
        }
        else
        {
            final Activity activity = resumed_activity();
            final Intent intent = new Intent(activity, MessageListActivity.class);
            intent.putExtra("friendnum", HelperFriend.tox_friend_by_public_key__wrapper(f.tox_public_key_string));
            activity.startActivity(intent);
        }
        wait_(WAIT_UI_SECONDS);
        Espresso.closeSoftKeyboard();
        wait_(WAIT_SHORT_SECONDS);
    }

    /**
     * Takes a screenshot of the whole screen. The whole screen is needed
     * because menus, bottom sheets and dialogs are separate windows that a
     * screenshot of the activity alone would not show.
     */
    private static void shot(final String what)
    {
        shot_number++;
        screenshot_full(String.format(java.util.Locale.US, "design_%03d_%s", shot_number, what));
    }

    /** Closes a bottom sheet, menu or dialog, or leaves the select mode. */
    private static void back()
    {
        // back on the bare main list would close the app, and every later
        // screenshot would fail. only press back there to close a sheet or menu.
        if ((resumed_activity() instanceof MainActivity) && activity_has_focus())
        {
            Log.i(TAG, "back: skipped, the main list is in front and nothing covers it");
            return;
        }
        try
        {
            Espresso.pressBack();
        }
        catch (Throwable e)
        {
            Log.i(TAG, "back: E:" + e.getMessage());
        }
        wait_(WAIT_SHORT_SECONDS);
    }

    /** Taps the entry with this text in an open popup menu or bottom sheet. */
    private static void tap_text(final int string_res_id)
    {
        onView(first_visible(withText(string_res_id))).perform(click());
        wait_(WAIT_SHORT_SECONDS);
    }

    /** Types into the search box of the chat (R.id of the SearchView is different for friend and group). */
    private static void type_search(final int search_view_id, final String text)
    {
        onView(allOf(withId(R.id.search_src_text),
                     isDescendantOfA(withId(search_view_id)))).perform(replaceText(text));
        Espresso.closeSoftKeyboard();
        wait_(WAIT_UI_SECONDS);
    }

    /** Sends one text message with the composer of the open chat. */
    private static void send_text(final String text)
    {
        onView(withId(R.id.ml_new_message)).perform(replaceText(text));
        onView(withId(R.id.ml_button_01)).perform(click());
        wait_(WAIT_SHORT_SECONDS);
    }

    /** Opens the three-dot menu of the chat header. */
    private static void open_chat_menu()
    {
        onView(withId(R.id.chat_more)).perform(click());
        wait_(WAIT_SHORT_SECONDS);
    }

    /** The tabs and what their screenshot is called. */
    private static final int[] TAB_IDS = {R.id.chat_tab_media, R.id.chat_tab_files, R.id.chat_tab_voice};
    private static final String[] TAB_NAMES = {"media", "files", "voice"};

    /** Opens Media, Files and Voice one after the other and takes a screenshot of each. */
    private static void tour_tabs(final String prefix)
    {
        for (int i = 0; i < TAB_IDS.length; i++)
        {
            final int tab_id = TAB_IDS[i];
            final String tab_name = TAB_NAMES[i];
            step(prefix + " tab " + tab_name, new Step()
            {
                @Override
                public void run()
                {
                    onView(withId(tab_id)).perform(click());
                    wait_(WAIT_TAB_DETAILS_SECONDS, "for the tab list and its sizes");
                    shot(prefix + "_tab_" + tab_name);
                }
            });
        }
        step(prefix + " back to tab all", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.chat_tab_all)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });
    }

    // ------------------------------------------------------------------
    // main list
    // ------------------------------------------------------------------

    private void tour_main_list()
    {
        step("main list: search", new Step()
        {
            @Override
            public void run()
            {
                // the search field is always visible
                onView(withId(R.id.main_search_edittext)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                onView(withId(R.id.main_search_edittext)).perform(replaceText(MAIN_LIST_SEARCH_TEXT));
                Espresso.closeSoftKeyboard();
                wait_(WAIT_UI_SECONDS);
                shot("main_list_search");
                // the icon at the end of the field clears the search
                onView(withId(R.id.main_search_icon)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        step("main list: row sheet (tap on the bell)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.f_notification_area))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("main_list_row_sheet");
                back();
            }
        });

        step("main list: select mode (long press on a row)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.f_name))).perform(longClick());
                wait_(WAIT_SHORT_SECONDS);
                shot("main_list_select_mode");
            }
        });

        step("main list: select mode, more sheet", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.main_select_more)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("main_list_select_more_sheet");
                back();
            }
        });

        step("main list: leave select mode", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.main_select_close)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        step("main list: pin (swipe right)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.outside_friend_info_container))).perform(swipeRight());
                wait_(WAIT_UI_SECONDS);
                shot("main_list_pinned");
            }
        });

        step("main list: unpin sheet (swipe left)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.outside_friend_info_container))).perform(swipeLeft());
                wait_(WAIT_UI_SECONDS);
                shot("main_list_unpin_sheet");
                // answer "Unpin", so the list is as before for the next screenshots
                tap_text(R.string.unpin_sheet_unpin);
                wait_(WAIT_UI_SECONDS);
            }
        });
    }

    /** Main list screenshots that were added later (at the end of the tour). */
    private void tour_main_list_more()
    {
        step("main list: status pill info sheet (tap on a pill)", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.tox_health_container)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("main_list_pill_sheet");
                back();
            }
        });
    }

    // ------------------------------------------------------------------
    // friend chat
    // ------------------------------------------------------------------

    private void tour_friend_chat()
    {
        step("friend: open chat", new Step()
        {
            @Override
            public void run()
            {
                open_test_friend_chat();
            }
        });

        step("friend: wait for the files of the test friend", new Step()
        {
            @Override
            public void run()
            {
                long loops = 0;
                int count_files = orma.selectFromFileDB().path_nameLike("mp3").count();
                while ((count_files < 1) && (loops < FILE_WAIT_MAX_LOOPS))
                {
                    wait_(FILE_WAIT_LOOP_SECONDS);
                    loops++;
                    count_files = orma.selectFromFileDB().path_nameLike("mp3").count();
                }
                Log.i(TAG, "FT(S) FOUND: num files=" + count_files);
            }
        });

        step("friend: send text messages", new Step()
        {
            @Override
            public void run()
            {
                send_text("Hello, this is the new " + SEARCH_WORD);
                send_text("Second message, same sender, so it sits close to the first");
                send_text("A link: https://github.com/zoff99/trifa_ma and a third " + SEARCH_WORD + " message");
                Espresso.closeSoftKeyboard();
                wait_(WAIT_UI_SECONDS);
                shot("friend_chat");
            }
        });

        step("friend: header menu", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                shot("friend_header_menu");
                back();
            }
        });

        step("friend: message sheet (tap on a message)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("friend_message_sheet");
            }
        });

        step("friend: info sheet", new Step()
        {
            @Override
            public void run()
            {
                tap_text(R.string.chat_sheet_info);
                shot("friend_info_sheet");
                back();
            }
        });

        step("friend: select mode (long press on a message)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(longClick());
                wait_(WAIT_SHORT_SECONDS);
                shot("friend_select_mode");
                back();
            }
        });

        step("friend: search", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                tap_text(R.string.chat_search);
                type_search(R.id.search_view_messages, SEARCH_WORD);
                shot("friend_search_hits");
            }
        });

        step("friend: search with no hit", new Step()
        {
            @Override
            public void run()
            {
                type_search(R.id.search_view_messages, "zzz-no-such-text-zzz");
                shot("friend_search_no_hit");
                onView(withId(R.id.chat_search_close)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        tour_tabs("friend");

        step("friend: files tab, select mode (long press on a file)", new Step()
        {
            @Override
            public void run()
            {
                // the test friend sends mp3 files. if it never came online,
                // the Voice tab is empty and there is nothing to long press.
                if (orma.selectFromFileDB().path_nameLike("mp3").count() < 1)
                {
                    Log.i(TAG, "STEP SKIPPED: no mp3 file from the test friend");
                    return;
                }
                onView(withId(R.id.chat_tab_voice)).perform(click());
                wait_(WAIT_TAB_DETAILS_SECONDS);
                onView(first_visible(withText(org.hamcrest.CoreMatchers.containsString("mp3")))).perform(longClick());
                wait_(WAIT_SHORT_SECONDS);
                shot("friend_tab_select_mode");
                back();
                onView(withId(R.id.chat_tab_all)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        step("friend: call confirm sheet", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.ml_phone_icon)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("friend_call_confirm_sheet");
                // back = no call
                back();
            }
        });

        step("friend: emoji picker", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.insert_emoji)).perform(click());
                wait_(WAIT_UI_SECONDS);
                shot("friend_emoji_picker");
                // the same button closes the emoji picker again
                onView(withId(R.id.insert_emoji)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                Espresso.closeSoftKeyboard();
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        step("friend: link sheet", new Step()
        {
            @Override
            public void run()
            {
                // the same sheet a tap on a link in a message opens.
                // the activity must be read here on the test thread:
                // resumed_activity() can not run on the main thread.
                final Activity chat = resumed_activity();
                if (chat == null)
                {
                    throw new RuntimeException("no chat screen in front");
                }
                getInstrumentation().runOnMainSync(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        LinkSheet.show_url(chat, EXAMPLE_LINK);
                    }
                });
                wait_(WAIT_SHORT_SECONDS);
                shot("friend_link_sheet");
                back();
            }
        });

        step("friend: large font size", new Step()
        {
            @Override
            public void run()
            {
                // bubbles and the message input grow with the setting "Font size".
                // reopen the chat, so it is drawn with the new size.
                set_font_size(FONT_SIZE_LARGE);
                try
                {
                    go_to_main_list();
                    open_test_friend_chat();
                    onView(withId(R.id.ml_new_message)).perform(replaceText("Large text \uD83D\uDE00 " + SEARCH_WORD));
                    Espresso.closeSoftKeyboard();
                    wait_(WAIT_SHORT_SECONDS);
                    shot("friend_chat_large_font");
                    onView(withId(R.id.ml_new_message)).perform(replaceText(""));
                }
                finally
                {
                    // always put the setting back, also when a part above failed
                    set_font_size(font_size_at_start);
                }
                go_to_main_list();
                open_test_friend_chat();
            }
        });

        step("friend: info screen", new Step()
        {
            @Override
            public void run()
            {
                final com.zoffcc.applications.sorm.FriendList f = test_friend();
                final Activity activity = resumed_activity();
                final Intent intent = new Intent(activity, FriendInfoActivity.class);
                intent.putExtra("friendnum", HelperFriend.tox_friend_by_public_key__wrapper(f.tox_public_key_string));
                activity.startActivity(intent);
                wait_(WAIT_UI_SECONDS);
                shot("friend_info_screen");
                back();
            }
        });

        step("friend: leave chat", new Step()
        {
            @Override
            public void run()
            {
                Espresso.closeSoftKeyboard();
                back();
            }
        });
    }

    // ------------------------------------------------------------------
    // group chat
    // ------------------------------------------------------------------

    /** Creates a private group like the app does (MainActivity, "create_group"). */
    private static String create_test_group()
    {
        final long group_num = MainActivity.tox_group_new(
                ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PRIVATE.value, TEST_GROUP_NAME,
                TEST_GROUP_SELF_NAME);
        Log.i(TAG, "create_test_group: group_num=" + group_num);
        if (group_num < 0)
        {
            return null;
        }
        final ByteBuffer group_id_buffer = ByteBuffer.allocateDirect(TRIFAGlobals.GROUP_ID_LENGTH * 2);
        if (MainActivity.tox_group_get_chat_id(group_num, group_id_buffer) != 0)
        {
            return null;
        }
        final byte[] group_id_bytes = new byte[TRIFAGlobals.GROUP_ID_LENGTH];
        group_id_buffer.get(group_id_bytes, 0, TRIFAGlobals.GROUP_ID_LENGTH);
        final String group_id = HelperGeneric.bytes_to_hex(group_id_bytes).toLowerCase();
        HelperGroup.add_group_wrapper(0, group_num, group_id, MainActivity.tox_group_get_privacy_state(group_num));
        HelperGroup.set_group_active(group_id);
        return group_id;
    }

    /** Writes one example text message of the group into the database. */
    private static void add_group_message(final String group_id, final String peer_key, final String peer_name,
                                          final boolean outgoing, final String text, final boolean is_private,
                                          final String private_to_key, final int sync_confirmations,
                                          final long timestamp)
    {
        final com.zoffcc.applications.sorm.GroupMessage m = new com.zoffcc.applications.sorm.GroupMessage();
        m.is_new = false;
        m.tox_group_peer_pubkey = peer_key;
        m.tox_group_peername = peer_name;
        m.direction = outgoing ? 1 : 0;
        m.TOX_MESSAGE_TYPE = 0;
        m.read = true;
        m.private_message = is_private ? 1 : 0;
        m.sent_privately_to_tox_group_peer_pubkey = private_to_key;
        m.group_identifier = group_id;
        m.TRIFA_MESSAGE_TYPE = TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT.value;
        m.sent_timestamp = timestamp;
        m.rcvd_timestamp = timestamp;
        m.text = text;
        m.message_id_tox = "";
        m.was_synced = (sync_confirmations > 0);
        m.sync_confirmations = sync_confirmations;
        m.TRIFA_SYNC_TYPE = TRIFAGlobals.TRIFA_SYNC_TYPE.TRIFA_SYNC_TYPE_NONE.value;
        m.tox_group_peer_role = -1;
        HelperGroup.insert_into_group_message_db(m, false);
    }

    /** A short conversation that shows stripes, sender grouping, delivery dots and private bubbles. */
    private static void add_example_group_messages(final String group_id)
    {
        final long group_num = HelperGroup.tox_group_by_groupid__wrapper(group_id);
        final String self_key = MainActivity.tox_group_self_get_public_key(group_num);
        final String[][] lines = {
                // who, text, kind ("" = normal, "private_in", "private_out", "synced", "out")
                {"alice", "Release is up, please test the new " + SEARCH_WORD, ""},
                {"alice", "Same sender again: no name, small gap", ""},
                {"bob", "Works fine here, this one came in by sync", "synced"},
                {"self", "Thanks! Which phone is it?", "out"},
                {"carol", "Can you send me the debug log?", "private_in"},
                {"self", "Sure, sending it now", "private_out"},
                {"dave", "Last " + SEARCH_WORD + " message from Dave", ""},
                };
        long timestamp = System.currentTimeMillis() - (lines.length * EXAMPLE_MESSAGE_STEP_MS);
        for (String[] line : lines)
        {
            final String who = line[0];
            final String text = line[1];
            final String kind = line[2];
            String key = self_key;
            String name = null;
            if (who.equals("alice"))
            {
                key = PEER_ALICE_KEY;
                name = PEER_ALICE_NAME;
            }
            else if (who.equals("bob"))
            {
                key = PEER_BOB_KEY;
                name = PEER_BOB_NAME;
            }
            else if (who.equals("carol"))
            {
                key = PEER_CAROL_KEY;
                name = PEER_CAROL_NAME;
            }
            else if (who.equals("dave"))
            {
                key = PEER_DAVE_KEY;
                name = PEER_DAVE_NAME;
            }
            final boolean outgoing = who.equals("self");
            final boolean is_private = kind.startsWith("private");
            String private_to_key = null;
            if (kind.equals("private_out"))
            {
                private_to_key = PEER_CAROL_KEY;
            }
            int sync_confirmations = 0;
            if (kind.equals("synced"))
            {
                sync_confirmations = SYNC_CONFIRMATIONS_EXAMPLE;
            }
            add_group_message(group_id, key, name, outgoing, text, is_private, private_to_key, sync_confirmations,
                              timestamp);
            timestamp = timestamp + EXAMPLE_MESSAGE_STEP_MS;
        }
    }

    /**
     * Fills the peer panel with made-up peers, to show every role, the
     * "New" badge, a long name, own row, a muted peer and offline peers.
     * The real list has only ourselves, because nobody else is in the group.
     */
    private static void fill_peer_panel_with_examples()
    {
        getInstrumentation().runOnMainSync(new Runnable()
        {
            @Override
            public void run()
            {
                final ChatPeerPanel panel = MainActivity.group_message_list_activity.group_peer_panel;
                final int online_count = 4;
                final int offline_count = 2;
                panel.clear(online_count, offline_count);
                // pubkey, name, role, connection (UDP / TCP / none), self, muted, new
                panel.add_peer(PEER_ALICE_KEY, PEER_ALICE_NAME, ChatPeerPanel.ROLE_FOUNDER, PEER_CONNECTION_UDP,
                               false, false, false);
                panel.add_peer(PEER_BOB_KEY, PEER_BOB_NAME, ChatPeerPanel.ROLE_MODERATOR, PEER_CONNECTION_UDP,
                               false, false, false);
                panel.add_peer(PEER_CAROL_KEY, PEER_CAROL_NAME, ChatPeerPanel.ROLE_USER, PEER_CONNECTION_TCP,
                               false, false, true);
                panel.add_peer(PEER_SELF_KEY, TEST_GROUP_SELF_NAME, ChatPeerPanel.ROLE_USER, PEER_CONNECTION_UDP,
                               true, false, false);
                panel.add_peer(PEER_EVE_KEY, PEER_EVE_NAME, ChatPeerPanel.ROLE_OBSERVER, PEER_CONNECTION_NONE,
                               false, true, true);
                panel.add_peer(PEER_DAVE_KEY, PEER_DAVE_NAME, "", PEER_CONNECTION_NONE,
                               false, false, false);
            }
        });
    }

    /** Opens the chat of the test group directly, like a tap on it in the main list does. */
    private static void open_test_group_chat()
    {
        final Activity activity = resumed_activity();
        final Intent intent = new Intent(activity, GroupMessageListActivity.class);
        intent.putExtra("group_id", test_group_id);
        activity.startActivity(intent);
        wait_(WAIT_UI_SECONDS);
        Espresso.closeSoftKeyboard();
        wait_(WAIT_SHORT_SECONDS);
    }

    private void tour_group_chat()
    {
        step("group: create group and example messages", new Step()
        {
            @Override
            public void run()
            {
                test_group_id = create_test_group();
                Log.i(TAG, "test group id=" + test_group_id);
                add_example_group_messages(test_group_id);
            }
        });

        if (test_group_id == null)
        {
            Log.i(TAG, "no test group: the group part of the tour is skipped");
            return;
        }

        step("group: open chat", new Step()
        {
            @Override
            public void run()
            {
                open_test_group_chat();
                shot("group_chat");
            }
        });

        step("group: header menu", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                shot("group_header_menu");
                back();
            }
        });

        step("group: peer panel (real list)", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                tap_text(R.string.chat_participants);
                wait_(WAIT_SHORT_SECONDS);
                shot("group_peer_panel_real");
            }
        });

        step("group: peer panel (example peers, all roles)", new Step()
        {
            @Override
            public void run()
            {
                fill_peer_panel_with_examples();
                wait_(WAIT_SHORT_SECONDS);
                shot("group_peer_panel_examples");
                back();
            }
        });

        step("group: message sheet (tap on a message)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("group_message_sheet");
            }
        });

        step("group: info sheet", new Step()
        {
            @Override
            public void run()
            {
                tap_text(R.string.chat_sheet_info);
                shot("group_info_sheet");
                back();
            }
        });

        step("group: select mode (long press on a message)", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(longClick());
                wait_(WAIT_SHORT_SECONDS);
                shot("group_select_mode");
                back();
            }
        });

        step("group: private message peer picker", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.ml_button_private)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                // nobody else is online in the test group, so this shows the empty picker
                shot("group_private_peer_picker");
                back();
            }
        });

        step("group: search", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                tap_text(R.string.chat_search);
                type_search(R.id.group_search_view_messages, SEARCH_WORD);
                shot("group_search_hits");
            }
        });

        step("group: search with no hit", new Step()
        {
            @Override
            public void run()
            {
                type_search(R.id.group_search_view_messages, "zzz-no-such-text-zzz");
                shot("group_search_no_hit");
                onView(withId(R.id.chat_search_close)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });

        // the test group has no files, so these show the empty tab lists
        tour_tabs("group");

        step("group: info screen", new Step()
        {
            @Override
            public void run()
            {
                final Activity activity = resumed_activity();
                final Intent intent = new Intent(activity, GroupInfoActivity.class);
                intent.putExtra("group_id", test_group_id);
                activity.startActivity(intent);
                wait_(WAIT_UI_SECONDS);
                shot("group_info_screen");
                back();
            }
        });

        step("group: invite a friend (picker)", new Step()
        {
            @Override
            public void run()
            {
                // the same screen the "add friend" button of the group opens
                final Activity activity = resumed_activity();
                final Intent intent = new Intent(activity, FriendSelectSingleActivity.class);
                intent.putExtra("group_id", test_group_id);
                activity.startActivity(intent);
                wait_(WAIT_UI_SECONDS);
                shot("group_invite_picker");
            }
        });

        step("group: invite picker, friend picked", new Step()
        {
            @Override
            public void run()
            {
                // only picks the row: the invite is sent only with the button, which is not pressed
                onView(first_visible(withId(R.id.textViewName))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("group_invite_picker_picked");
                back();
            }
        });
    }

    // ------------------------------------------------------------------
    // share to TRIfA (friend picker with the preview of what is shared)
    // ------------------------------------------------------------------

    /** Starts the share screen like another app does. Nothing is sent: the picker is left with back. */
    private static void start_share(final String type, final String text, final android.net.Uri stream)
    {
        final Activity activity = resumed_activity();
        final Intent intent = new Intent(activity, ShareActivity.class);
        intent.setAction(Intent.ACTION_SEND);
        intent.setType(type);
        if (text != null)
        {
            intent.putExtra(Intent.EXTRA_TEXT, text);
        }
        if (stream != null)
        {
            intent.putExtra(Intent.EXTRA_STREAM, stream);
        }
        activity.startActivity(intent);
        wait_(WAIT_UI_SECONDS);
        Espresso.closeSoftKeyboard();
    }

    private void tour_share()
    {
        step("share: text, picker", new Step()
        {
            @Override
            public void run()
            {
                start_share("text/plain", "Look at this " + SEARCH_WORD + ": " + EXAMPLE_LINK, null);
                shot("share_text_picker");
            }
        });

        step("share: text, friend picked", new Step()
        {
            @Override
            public void run()
            {
                // only picks the row: it is sent only with the button, which is not pressed
                onView(first_visible(withId(R.id.textViewName))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("share_text_picker_picked");
            }
        });

        step("share: picker search", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.picker_search_button)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                onView(withId(R.id.picker_search_field)).perform(replaceText(MAIN_LIST_SEARCH_TEXT));
                Espresso.closeSoftKeyboard();
                wait_(WAIT_SHORT_SECONDS);
                shot("share_picker_search");
            }
        });

        go_to_main_list();

        step("share: photo, picker", new Step()
        {
            @Override
            public void run()
            {
                start_share("image/jpeg", null, android.net.Uri.parse(EXAMPLE_PHOTO_URI));
                shot("share_photo_picker");
            }
        });

        go_to_main_list();
    }

    // ------------------------------------------------------------------
    // other screens, opened directly
    // ------------------------------------------------------------------

    /** Opens a screen that needs no extras, takes a screenshot and goes back. */
    private static void screen_shot_of(final String name, final Class<?> activity_class, final long wait_seconds)
    {
        step("screen: " + name, new Step()
        {
            @Override
            public void run()
            {
                final Activity activity = resumed_activity();
                activity.startActivity(new Intent(activity, activity_class));
                wait_(wait_seconds);
                Espresso.closeSoftKeyboard();
                wait_(WAIT_SHORT_SECONDS);
                shot("screen_" + name);
            }
        });
        go_to_main_list();
    }

    private void tour_screens()
    {
        screen_shot_of("settings", SettingsActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("profile", ProfileActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("add_friend", AddFriendActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("add_private_group", AddPrivateGroupActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("add_public_group", AddPublicGroupActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("maintenance", MaintenanceActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("encrypted_storage", VfsBrowserActivity.class, WAIT_SLOW_SCREEN_SECONDS);
        screen_shot_of("change_password", PasswordChangeActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("language", SelectLanguageActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("statistics", HistoryChartActivity.class, WAIT_SLOW_SCREEN_SECONDS);
        screen_shot_of("export", ExportActivity.class, WAIT_UI_SECONDS);
    }

    // ------------------------------------------------------------------
    // dark mode (last, because it restarts the screens)
    // ------------------------------------------------------------------

    /** Sets the setting "Font size" (saved, so a restart of a screen keeps it). */
    private static void set_font_size(final int size_index)
    {
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(
                getInstrumentation().getTargetContext());
        settings.edit().putString("global_font_size", "" + size_index).commit();
        MainActivity.PREF__global_font_size = size_index;
        Log.i(TAG, "font size set to " + size_index);
    }

    private static void set_night_mode(final int mode)
    {
        getInstrumentation().runOnMainSync(new Runnable()
        {
            @Override
            public void run()
            {
                AppCompatDelegate.setDefaultNightMode(mode);
            }
        });
        wait_(WAIT_THEME_CHANGE_SECONDS, "for the screens to restart with the new theme");
    }

    private void tour_dark_mode()
    {
        step("dark: switch on, group chat", new Step()
        {
            @Override
            public void run()
            {
                set_night_mode(AppCompatDelegate.MODE_NIGHT_YES);
                if (test_group_id == null)
                {
                    Log.i(TAG, "no test group: no dark group chat");
                    return;
                }
                open_test_group_chat();
                shot("dark_group_chat");
            }
        });

        step("dark: group peer panel (example peers)", new Step()
        {
            @Override
            public void run()
            {
                open_chat_menu();
                tap_text(R.string.chat_participants);
                fill_peer_panel_with_examples();
                wait_(WAIT_SHORT_SECONDS);
                shot("dark_group_peer_panel");
                back();
            }
        });

        step("dark: group message sheet", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("dark_group_message_sheet");
                back();
            }
        });

        step("dark: friend chat", new Step()
        {
            @Override
            public void run()
            {
                // leave the group chat, then open the test friend
                go_to_main_list();
                shot("dark_main_list");
                open_test_friend_chat();
                shot("dark_friend_chat");
            }
        });

        step("dark: friend message sheet", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.m_text))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("dark_friend_message_sheet");
                back();
            }
        });

        step("dark: friend voice tab", new Step()
        {
            @Override
            public void run()
            {
                onView(withId(R.id.chat_tab_voice)).perform(click());
                wait_(WAIT_TAB_DETAILS_SECONDS);
                shot("dark_friend_tab_voice");
            }
        });

        go_to_main_list();

        step("dark: main list row sheet", new Step()
        {
            @Override
            public void run()
            {
                onView(first_visible(withId(R.id.f_notification_area))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("dark_main_list_row_sheet");
                back();
            }
        });

        step("dark: share picker, friend picked", new Step()
        {
            @Override
            public void run()
            {
                start_share("text/plain", "Look at this " + SEARCH_WORD + ": " + EXAMPLE_LINK, null);
                onView(first_visible(withId(R.id.textViewName))).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot("dark_share_picker_picked");
            }
        });

        go_to_main_list();
        screen_shot_of("dark_settings", SettingsActivity.class, WAIT_UI_SECONDS);
        screen_shot_of("dark_maintenance", MaintenanceActivity.class, WAIT_UI_SECONDS);

        step("dark: switch off again", new Step()
        {
            @Override
            public void run()
            {
                set_night_mode(AppCompatDelegate.MODE_NIGHT_NO);
            }
        });
    }

    /** The chat background screen: without a photo, and with one. */
    private void tour_chat_background()
    {
        screen_shot_of("chat_background_default", ChatBackgroundActivity.class, WAIT_UI_SECONDS);

        step("chat background: use a photo", new Step()
        {
            @Override
            public void run()
            {
                final Bitmap photo = Bitmap.createBitmap(BACKGROUND_PHOTO_W, BACKGROUND_PHOTO_H,
                                                         Bitmap.Config.ARGB_8888);
                photo.eraseColor(Color.CYAN);
                ChatBackground.save_photo(getTargetContext(), photo);
            }
        });
        screen_shot_of("chat_background_photo", ChatBackgroundActivity.class, WAIT_UI_SECONDS);

        step("chat background: back to the default", new Step()
        {
            @Override
            public void run()
            {
                ChatBackground.remove_photo(getTargetContext());
            }
        });
    }

    /** The sidebar of the main list, in light and dark mode. */
    private void tour_main_sidebar()
    {
        shot_main_sidebar("main_sidebar");

        step("dark: switch on, main sidebar", new Step()
        {
            @Override
            public void run()
            {
                set_night_mode(AppCompatDelegate.MODE_NIGHT_YES);
            }
        });
        go_to_main_list();
        shot_main_sidebar("dark_main_sidebar");

        step("dark: switch off again", new Step()
        {
            @Override
            public void run()
            {
                set_night_mode(AppCompatDelegate.MODE_NIGHT_NO);
            }
        });
    }

    private void shot_main_sidebar(final String what)
    {
        step(what, new Step()
        {
            @Override
            public void run()
            {
                // the button with three lines opens the sidebar, and closes it again
                onView(withContentDescription(R.string.main_sidebar_menu)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
                shot(what);
                onView(withContentDescription(R.string.main_sidebar_menu)).perform(click());
                wait_(WAIT_SHORT_SECONDS);
            }
        });
    }

    /** The maintenance page with only the cards that show the library versions. */
    private void tour_technical_info()
    {
        step("screen: technical info", new Step()
        {
            @Override
            public void run()
            {
                final Activity activity = resumed_activity();
                activity.startActivity(new Intent(activity, MaintenanceActivity.class));
                wait_(WAIT_UI_SECONDS);
                show_only_technical_info(resumed_activity());
                wait_(WAIT_SHORT_SECONDS);
                shot("screen_technical_info");
            }
        });
        go_to_main_list();
    }

    /** Hides everything else on the page, so all technical cards fit on one screen. */
    private static void show_only_technical_info(final Activity activity)
    {
        getInstrumentation().runOnMainSync(new Runnable()
        {
            @Override
            public void run()
            {
                final ViewGroup page = activity.findViewById(R.id.buttons_large_view);
                for (int i = 0; i < page.getChildCount(); i++)
                {
                    page.getChildAt(i).setVisibility(View.GONE);
                }
                for (final int card_id : TECHNICAL_INFO_CARDS)
                {
                    activity.findViewById(card_id).setVisibility(View.VISIBLE);
                }
            }
        });
    }

    // 1. Add this helper method to your test class
    /**
     * The first matching view that is (almost) fully on the screen.
     * Espresso only taps or swipes a view that is at least 90 percent visible.
     * In a scrolled list the first match is often cut at the top, so skip those.
     */
    public static Matcher<View> first_visible(final Matcher<View> matcher)
    {
        return first(allOf(matcher, isDisplayingAtLeast(TAP_MIN_VISIBLE_PERCENT)));
    }

    public static <T> Matcher<T> first(final Matcher<T> matcher) {
        return new BaseMatcher<T>() {
            boolean isFirst = true;

            @Override
            public boolean matches(final Object item) {
                if (isFirst && matcher.matches(item)) {
                    isFirst = false;
                    return true;
                }
                return false;
            }

            @Override
            public void describeTo(final Description description) {
                description.appendText("should return first matching item");
            }
        };
    }


    private static void testwrite(final String num, final String text)
    {
        final String file_with_path = currentActivity.getExternalFilesDir(null).getAbsolutePath() + "/" + num + ".txt";
        try
        {
            java.io.File file = new java.io.File(file_with_path);
            java.io.FileOutputStream fileOutput = new java.io.FileOutputStream(file);
            java.io.OutputStreamWriter outputStreamWriter = new java.io.OutputStreamWriter(fileOutput);
            outputStreamWriter.write(text);
            outputStreamWriter.flush();
            fileOutput.getFD().sync();
            outputStreamWriter.close();
            Log.i(TAG, "testwrite:write text: "+ file_with_path);
        }
        catch (Exception e)
        {
            Log.i(TAG, "testwrite:ERROR writing text: "+ file_with_path + " E:" + e.getMessage());
            e.printStackTrace();
        }
    }


    private static void screenshot_full(final String num)
    {
        try
        {
            writeToTestStorage(Screenshot.capture().getBitmap(), "test_" + num);
            Log.i(TAG, "capture full screenshot: "+ "test_" + num + ".png");
        }
        catch (Exception e)
        {
            Log.i(TAG, "ERROR on capturing full screenshot: "+ "test_" + num + ".png" + " E:" + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void screenshot(final String num)
    {
        try
        {
            writeToTestStorage(captureToBitmap(onView(isRoot())), "test_" + num);
            Log.i(TAG, "capture screenshot: "+ "test_" + num + ".png");
        }
        catch (Exception e)
        {
            Log.i(TAG, "ERROR on ca pturing screenshot: "+ "test_" + num + ".png" + " E:" + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void wait_(final long seconds)
    {
        wait_(seconds, null);
    }

    private static void wait_(final long seconds, String custom_message_addon)
    {
        if (custom_message_addon != null)
        {
            Log.i(TAG, "sleeping " + seconds + " seconds " + custom_message_addon);
        }
        else
        {
            Log.i(TAG, "sleeping " + seconds + " seconds");
        }
        SystemClock.sleep(seconds * 1000);
        Log.i(TAG, "sleeping ended");
    }

    private static Matcher<View> getElementFromMatchAtPosition(final Matcher<View> matcher, final int position)
    {
        return new BaseMatcher<View>()
        {
            int counter = 0;

            @Override
            public boolean matches(final Object item)
            {
                if (matcher.matches(item))
                {
                    if (counter == position)
                    {
                        counter++;
                        return true;
                    }
                    counter++;
                }
                return false;
            }

            @Override
            public void describeTo(final Description description)
            {
                description.appendText("Element at hierarchy position " + position);
            }
        };
    }

    private static void cause_error(int errnum)
    {
        Log.i(TAG, "___ERROR_at_TESTS___:" + errnum);
        if (errnum == 1)
        {
            onView(withId(R.id.bugButton1)).perform(replaceText(MOCK_PASSWORD));
        }
        else if (errnum == 2)
        {
            onView(withId(R.id.bugButton2)).perform(replaceText(MOCK_PASSWORD));
        }
        else if (errnum == 3)
        {
            onView(withId(R.id.bugButton3)).perform(replaceText(MOCK_PASSWORD));
        }
        else
        {
            onView(withId(R.id.bugButton)).perform(replaceText(MOCK_PASSWORD));
        }
    }

    public void setSharedPrefs()
    {
        SharedPreferences sharedPreferences =
                PreferenceManager.getDefaultSharedPreferences(getInstrumentation().getTargetContext());
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean("window_security", false);
        editor.commit();
        Log.i(TAG, "Setting up shared prefs");
    }

    @Before
    public void setUp() throws Exception
    {
        Log.i(TAG, "setUp");
    }

    @After
    public void tearDown() throws Exception
    {
        Log.i(TAG, "tearDown");
    }

    public Activity getActivityInstance()
    {
        getInstrumentation().runOnMainSync(new Runnable()
        {
            public void run()
            {
                Collection resumedActivities = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(
                        RESUMED);
                if (resumedActivities.iterator().hasNext())
                {
                    currentActivity = (Activity) resumedActivities.iterator().next();
                }
            }
        });

        return currentActivity;
    }

    public void grant_permissions()
    {
        // ----- persmission -----
        ArrayList<String> permissions = new ArrayList<>();
        permissions.add(Manifest.permission.CAMERA);
        permissions.add(Manifest.permission.RECORD_AUDIO);
        permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        for (int i = 0; i < permissions.size(); i++)
        {
            String command = String.format("pm grant %s %s", getTargetContext().getPackageName(), permissions.get(i));
            getInstrumentation().getUiAutomation().executeShellCommand(command);
            // wait a bit until the command is finished
            SystemClock.sleep(2000);
        }
        // ----- persmission -----
    }

    public String getViewInteractionText(ViewInteraction matcher)
    {
        final String[] text = new String[1];
        ViewAction va = new ViewAction()
        {
            @Override
            public Matcher<View> getConstraints()
            {
                return isAssignableFrom(TextView.class);
            }

            @Override
            public String getDescription()
            {
                return "Text of the view";
            }

            @Override
            public void perform(UiController uiController, View view)
            {
                TextView tv = (TextView) view;
                text[0] = tv.getText().toString();
            }
        };

        matcher.perform(va);
        return text[0];
    }
}
