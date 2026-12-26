/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
 * <p>
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * version 2 as published by the Free Software Foundation.
 * <p>
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * <p>
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the
 * Free Software Foundation, Inc., 51 Franklin Street, Fifth Floor,
 * Boston, MA  02110-1301, USA.
 */

package com.zoffcc.applications.trifa;

import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.util.Log;
import android.widget.ImageView;

import com.zoffcc.applications.logging.Logging;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;
import mehdi.sakout.aboutpage.AboutPage;
import mehdi.sakout.aboutpage.Element;

import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGeneric.get_trifa_build_str;
import static com.zoffcc.applications.trifa.MainActivity.main_activity_s;

public class Aboutpage extends AppCompatActivity implements Logging.AsyncResponse
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int LOG_TEST_DP = 200;

    private static final String TAG = "trifa.Aboutpage";
    ProgressDialog progressDialog2 = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        buildAboutPage();

        bindAboutIcon();
    }

    private void bindAboutIcon()
    {
        try
        {
            // find the large top icon in aboutpage layout
            ImageView icon_big = (ImageView) findViewById(R.id.image);
            Log.i(TAG, "onCreate:icon_big=" + icon_big);

            final Bitmap bm1 = BitmapFactory.decodeResource(getResources(), R.drawable.web_hi_res_512);
            Log.i(TAG, "onCreate:bm1.getWidth()=" + bm1.getWidth() + " bm1.getHeight()=" +
                       bm1.getHeight());
            final Bitmap bm1_scaled = Bitmap.createScaledBitmap(bm1, (int) dp2px(200), (int) dp2px(200), true);
            Log.i(TAG, "onCreate:dp2px(200)=" + dp2px(LOG_TEST_DP));

            icon_big.setImageBitmap(bm1_scaled);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "onCreate:EE2:" + e.getMessage());
        }
    }

    /** Adds one row to the about page: the name of a library that opens its website. */
    private void add_library_link(final AboutPage aboutPage, final String title, final String url)
    {
        try
        {
            final Element element = new Element();
            element.setTitle(title);
            element.setIntent(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            aboutPage.addItem(element);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void buildAboutPage()
    {
        try
        {
            AboutPage aboutPage = create_about_page_with_libraries();
            //  --------------------------------
            //  --------- used libs ------------

            setContentView(aboutPage.create());
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "onCreate:EE1:" + e.getMessage());
        }
    }

    /** Part of buildAboutPage(): creates the about page with the links and the list of used libraries. */
    private AboutPage create_about_page_with_libraries() throws Exception
    {
        AboutPage aboutPage = new AboutPage(this).
                isRTL(false).
                setImage(R.drawable.web_hi_res_512).
                addWebsite("https://github.com/zoff99/trifa_ma/blob/master/README.md");

        add_about_page_links(aboutPage);

        //  --------------------------------
        Element el2 = null;
        //  --------------------------------
        //  --------------------------------
        //  --------------------------------
        //  --------- used libs ------------
        el2 = new Element();
        el2.setTitle(getString(R.string.Aboutpage_8));
        el2.setIconDrawable(R.drawable.about_icon_github);
        aboutPage.addItem(el2);
        //  --------------------------------
        add_library_link(aboutPage, "com.mikepenz:materialdrawer", "https://github.com/mikepenz/MaterialDrawer");
        //  --------------------------------
        add_library_link(aboutPage, "com.mikepenz:google-material-typeface", "https://github.com/mikepenz/Android-Iconics");
        //  --------------------------------
        add_library_link(aboutPage, "com.mikepenz:fontawesome-typeface", "https://github.com/mikepenz/Android-Iconics");
        //  --------------------------------
        add_library_link(aboutPage, "com.mikepenz:material-design-iconic-typeface", "https://github.com/mikepenz/Android-Iconics");
        //  --------------------------------
        add_library_link(aboutPage, "com.google.zxing:core", "https://github.com/zxing/zxing");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.piasy:rxandroidaudio", "https://github.com/Piasy/RxAndroidAudio");
        //  --------------------------------
        add_library_link(aboutPage, "com.daimajia.swipelayout:library", "https://github.com/daimajia/AndroidSwipeLayout");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.zoff99:pkgs_guardianprojectIOCipher", "https://github.com/zoff99/pkgs_guardianprojectIOCipher");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.zoff99:pkgs_zoffccAndroidJDBC", "https://github.com/zoff99/pkgs_zoffccAndroidJDBC");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.zoff99:pkgs_hotchemiPermissionsdispatcher", "https://github.com/zoff99/pkgs_hotchemiPermissionsdispatcher");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.angads25:filepicker", "https://github.com/Angads25/android-filepicker");
        //  --------------------------------
        add_library_link(aboutPage, "io.github.l4digital:fastscroll", "https://github.com/L4Digital/FastScroll");
        //  --------------------------------
        add_library_link(aboutPage, "com.vanniktech:emoji-google", "https://github.com/vanniktech/Emoji");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.bumptech.glide:glide", "https://github.com/bumptech/glide");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.zoff99:pkgs_ToxAndroidRefImpl", "https://github.com/zoff99/pkgs_ToxAndroidRefImpl");
        //  --------------------------------
        add_library_link(aboutPage, "info.guardianproject.netcipher", "https://github.com/guardianproject/NetCipher");
        //  --------------------------------
        add_library_link(aboutPage, "com.google.code.gson", "https://github.com/google/gson");
        //  --------------------------------
        add_library_link(aboutPage, "net.lingala.zip4j", "https://github.com/srikanth-lingala/zip4j");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.medyo:android-about-page", "https://github.com/medyo/android-about-page");
        //  --------------------------------
        add_library_link(aboutPage, "de.hdodenhof:circleimageview", "https://github.com/hdodenhof/CircleImageView");
        //  --------------------------------
        add_library_link(aboutPage, "me.zhanghai.android.patternlock:library", "https://github.com/zhanghai/PatternLock");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.zoff99:pkgs_armchaAutoLinkTextView", "https://github.com/zoff99/pkgs_armchaAutoLinkTextView");
        //  --------------------------------
        add_library_link(aboutPage, "com.squareup.okhttp3", "https://github.com/square/okhttp");
        //  --------------------------------
        add_library_link(aboutPage, "com.daimajia.numberprogressbar", "https://github.com/daimajia/NumberProgressBar");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.lawloretienne:discreteslider", "https://github.com/lawloretienne/DiscreteSlider");
        //  --------------------------------
        add_library_link(aboutPage, "com.github.YarikSOffice:lingver", "https://github.com/YarikSOffice/lingver");
        return aboutPage;
    }

    /** Part of buildAboutPage(): adds the website, source code and commit links to the about page. */
    private void add_about_page_links(final AboutPage aboutPage) throws Exception
    {
        String abis = "??";
        try
        {
            abis = Build.SUPPORTED_ABIS[0];
        }
        catch(Exception e)
        {
            try
            {
                abis = Build.CPU_ABI;
            }
            catch(Exception e2)
            {
            }
        }

        aboutPage.setDescription(getString(R.string.Aboutpage_5a) + "\n" + getString(R.string.Aboutpage_5b) + " " +
                                 MainActivity.versionName + "\n\n" +
                                 "Build: " + get_trifa_build_str()  + "\n" +
                                 "BuildType: " + BuildConfig.BUILD_TYPE  + "\n" +
                                 "TRIfA commit hash: " + BuildConfig.GitHash +
                                 "\n" + "JNI commit hash: " + MainActivity.getNativeLibGITHASH() + "\n" +
                                 "c-toxcore commit hash: " + MainActivity.getNativeLibTOXGITHASH() + "\n" +
                                 "Android API Level: " + Build.VERSION.SDK_INT + "\n" +
                                 "CPU ABI: " + abis);

        Element tox_link = new Element();
        tox_link.setTitle(getString(R.string.Aboutpage_6));
        Intent tox_faq_page = new Intent(Intent.ACTION_VIEW, Uri.parse("https://tox.zoff.cc"));
        tox_link.setIntent(tox_faq_page);
        aboutPage.addItem(tox_link);


        Element trifa_commit = new Element();
        trifa_commit.setTitle(getString(R.string.about_commit_trifa));
        Intent trifa_commit_page = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://github.com/zoff99/trifa_ma/commit/" + BuildConfig.GitHash));
        trifa_commit.setIntent(trifa_commit_page);
        aboutPage.addItem(trifa_commit);

        Element jni_commit = new Element();
        jni_commit.setTitle(getString(R.string.about_commit_jni));
        Intent jni_commit_page = new Intent(Intent.ACTION_VIEW, Uri.parse(
                TRIFAGlobals.TRIFA_JNI_GITHUB_REPO_URL + "/commit/" + MainActivity.getNativeLibGITHASH()));
        jni_commit.setIntent(jni_commit_page);
        aboutPage.addItem(jni_commit);

        Element ct_commit = new Element();
        ct_commit.setTitle(getString(R.string.about_commit_toxcore));
        Intent ct_commit_page = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://github.com/zoff99/c-toxcore/commit/" + MainActivity.getNativeLibTOXGITHASH()));
        ct_commit.setIntent(ct_commit_page);
        aboutPage.addItem(ct_commit);
    }


    @Override
    public void processFinish(String output_part1)
    {
        String output = output_part1 + System.getProperty("line.separator") + System.getProperty("line.separator") +
                        "LastStackTrace:" + System.getProperty("line.separator") +
                        MainApplication.last_stack_trace_as_string;
        MainApplication.last_stack_trace_as_string = ""; // reset last stacktrace

        // String DATA_DEBUG_DIR = new File(getExternalFilesDir(null).getAbsolutePath() + "/crashes").toString();
        String DATA_DEBUG_DIR = new File(Environment.getExternalStorageDirectory().getAbsolutePath() +
                                         "/trifa/crashes").toString();

        String date = new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.GERMAN).format(new Date());
        String full_file_name = DATA_DEBUG_DIR + "/crash_" + date + ".txt";
        String full_file_name_suppl = DATA_DEBUG_DIR + "/crash_single.txt";
        String feedback_text = "If there is no file attached, please attach:\n" + full_file_name +
                               "\nto this email.";

        Logging.writeToFile(output, Aboutpage.this, full_file_name);

        try
        {
            new Handler().post(new Runnable()
            {
                @Override
                public void run()
                {
                    progressDialog2.dismiss();
                }
            });
        }
        catch (Exception ee)
        {
        }

        main_activity_s.sendEmailWithAttachment(this, "feedback@zanavi.cc", getString(R.string.Aboutpage_0) + " (a:" +
                                                                            android.os.Build.VERSION.SDK + ")",
                                                feedback_text, full_file_name,
                                                full_file_name_suppl);
    }
}
