package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.view.View;

import com.mikepenz.materialdrawer.AccountHeader;
import com.mikepenz.materialdrawer.AccountHeaderBuilder;
import com.mikepenz.materialdrawer.Drawer;
import com.mikepenz.materialdrawer.DrawerBuilder;
import com.mikepenz.materialdrawer.model.ProfileDrawerItem;
import com.mikepenz.materialdrawer.model.interfaces.IDrawerItem;
import com.mikepenz.materialdrawer.model.interfaces.IProfile;

import androidx.appcompat.widget.Toolbar;

/**
 * Builds the side drawer with the peers of a conference. Shared by the
 * conference chat screen and the conference audio screen.
 */
final class ConferenceDrawer
{
    private ConferenceDrawer()
    {
        // only static helpers
    }

    /** The header of the drawer: shows the profile item of the conference. */
    static AccountHeader build_header(final Activity activity, final ProfileDrawerItem profile_item)
    {
        return new AccountHeaderBuilder().
                withActivity(activity).
                withSelectionListEnabledForSingleProfile(false).
                withTextColor(activity.getResources().getColor(R.color.md_dark_primary_text)).
                withHeaderBackground(R.color.colorHeader).
                withCompactStyle(true).
                addProfiles(profile_item).
                withOnAccountHeaderListener(new AccountHeader.OnAccountHeaderListener()
                {
                    @Override
                    public boolean onProfileChanged(View view, IProfile profile, boolean currentProfile)
                    {
                        return false;
                    }
                }).build();
    }

    /** The drawer itself. A tap on an entry does nothing (the tap is used up). */
    static Drawer build_drawer(final Activity activity, final AccountHeader header, final Toolbar toolbar)
    {
        return new DrawerBuilder().
                withActivity(activity).
                withAccountHeader(header).
                withInnerShadow(false).
                withRootView(R.id.drawer_container).
                withShowDrawerOnFirstLaunch(false).
                withActionBarDrawerToggleAnimated(true).
                withActionBarDrawerToggle(true).
                withToolbar(toolbar).
                withTranslucentStatusBar(false).
                withOnDrawerItemClickListener(new Drawer.OnDrawerItemClickListener()
                {
                    @Override
                    public boolean onItemClick(View view, int position, IDrawerItem drawerItem)
                    {
                        return true;
                    }
                }).build();
    }
}
