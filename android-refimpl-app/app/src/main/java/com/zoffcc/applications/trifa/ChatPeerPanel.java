package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.amulyakhare.textdrawable.TextDrawable;
import com.l4digital.fastscroll.FastScroller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * The participants side panel of the group chat (our own component, no
 * drawer library). It slides in from the left and shows one row per peer:
 * letter avatar, "Name · abc123", the role and an online dot.
 * <p>
 * How to use it:
 * 1) new ChatPeerPanel(activity, drawer_layout, listener)
 * 2) clear(online, offline) starts a new list and sets the heading "Peers: 45 (10)"
 * 3) add_peer(...) adds one row at the end of the new list
 * The new list is shown in one step, shortly after the last call.
 * All methods must be called on the UI thread.
 */
public class ChatPeerPanel
{
    /** Role characters, the same as ToxVars.Tox_Group_Role.value_char(). */
    static final String ROLE_FOUNDER = "F";
    static final String ROLE_MODERATOR = "M";
    static final String ROLE_USER = "u";
    static final String ROLE_OBSERVER = "_";

    /** Name color of our own row and of peers with muted notifications. */
    private static final int COLOR_SELF_NAME = 0xFFFF5733;
    private static final int COLOR_MUTED_NAME = 0xFFD7B442;

    /** Dark mode only: how far the avatar color is pulled toward the panel color (0..1). */
    private static final float AVATAR_DIM_NIGHT = 0.35f;
    /** Text on the avatar: white on dark colors, almost black on bright colors. */
    private static final int AVATAR_TEXT_DARK = 0xDE000000;

    /** The short public key is drawn smaller than the name. */
    private static final float SMALL_TEXT_SIZE = 0.80f;

    /**
     * A new peer list arrives as clear() followed by many add_peer() calls.
     * The visible list is only swapped when no call came for this long, so
     * the list is never empty in between and keeps its scroll position.
     */
    private static final long SHOW_NEW_LIST_DELAY_MS = 150;

    /** Role badge sizes, in dp. */
    private static final int BADGE_RADIUS_DP = 20;
    private static final int BADGE_PAD_START_DP = 6;
    private static final int BADGE_PAD_END_DP = 8;
    private static final int BADGE_PAD_VERTICAL_DP = 2;
    private static final int BADGE_ICON_DP = 13;
    private static final int BADGE_ICON_GAP_DP = 3;
    private static final int BADGE_DASH_DP = 3;
    private static final int BADGE_DASH_GAP_DP = 2;
    private static final int BADGE_STROKE_DP = 1;

    /** Called when the user taps a participant row. */
    interface PeerClickListener
    {
        void on_peer_click(String peer_pubkey);
    }

    /** One participant row. */
    private static class Peer
    {
        String pubkey = "";
        String name = "";
        String role_char = "";
        boolean online = false;
        boolean self = false;
        boolean muted = false;
    }

    private final Activity activity;
    private final DrawerLayout drawer;
    private final View panel;
    private final TextView heading;
    private final PeerAdapter adapter;
    private final PeerClickListener click_listener;
    /** The rows on screen. */
    private List<Peer> peers = new ArrayList<Peer>();
    /** The rows of the list that is being built right now (null = none). */
    private List<Peer> incoming_peers = null;
    private long incoming_online_count = 0;
    private long incoming_offline_count = 0;

    private final Runnable show_incoming_list = new Runnable()
    {
        @Override
        public void run()
        {
            try
            {
                if (incoming_peers == null)
                {
                    return;
                }
                peers = incoming_peers;
                incoming_peers = null;
                adapter.notifyDataSetChanged();
                set_heading(incoming_online_count, incoming_offline_count);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    };

    ChatPeerPanel(Activity activity, DrawerLayout drawer, PeerClickListener click_listener)
    {
        this.activity = activity;
        this.drawer = drawer;
        this.click_listener = click_listener;
        this.panel = drawer.findViewById(R.id.chat_peer_panel);
        this.heading = panel.findViewById(R.id.chat_peer_panel_heading);
        this.adapter = new PeerAdapter();

        final RecyclerView list = panel.findViewById(R.id.chat_peer_panel_list);
        list.setLayoutManager(new LinearLayoutManager(activity));
        // the list is a FastScrollRecyclerView: it takes the fast scroller
        // bubble text from the adapter (FastScroller.SectionIndexer)
        list.setAdapter(adapter);
        set_heading(0, 0);
    }

    // ------------------------------------------------------------------
    // open / close
    // ------------------------------------------------------------------

    void open()
    {
        try
        {
            drawer.openDrawer(GravityCompat.START);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    void close()
    {
        try
        {
            drawer.closeDrawer(GravityCompat.START);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    boolean is_open()
    {
        try
        {
            return drawer.isDrawerOpen(GravityCompat.START);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    // ------------------------------------------------------------------
    // content
    // ------------------------------------------------------------------

    /** Waits a moment for more calls, then shows the new list in one step. */
    private void schedule_show_incoming_list()
    {
        panel.removeCallbacks(show_incoming_list);
        panel.postDelayed(show_incoming_list, SHOW_NEW_LIST_DELAY_MS);
    }

    /**
     * Starts a new, empty list with the given counts for the heading. The
     * old rows stay on screen until the new list is complete.
     */
    void clear(long online_count, long offline_count)
    {
        try
        {
            incoming_peers = new ArrayList<Peer>();
            incoming_online_count = online_count;
            incoming_offline_count = offline_count;
            schedule_show_incoming_list();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Adds one participant row at the end of the list.
     *
     * @param role_char "F", "M", "u" or "_" (see the ROLE_ constants). Anything
     *                  else means the role is not known: no role line is shown.
     */
    void add_peer(String pubkey, String name, String role_char, boolean online, boolean self, boolean muted)
    {
        try
        {
            final Peer peer = new Peer();
            peer.pubkey = (pubkey == null) ? "" : pubkey;
            peer.name = (name == null) ? "" : name;
            peer.role_char = (role_char == null) ? "" : role_char;
            peer.online = online;
            peer.self = self;
            peer.muted = muted;
            if (incoming_peers == null)
            {
                // add without clear() before: continue with a copy of the rows on screen
                incoming_peers = new ArrayList<Peer>(peers);
            }
            incoming_peers.add(peer);
            schedule_show_incoming_list();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Heading "Peers: 45 (10)": online peers in bold, offline peers in grey brackets. */
    private void set_heading(long online_count, long offline_count)
    {
        final SpannableStringBuilder text = new SpannableStringBuilder(
                activity.getString(R.string.chat_peer_panel_label));
        text.append(" ");
        final int online_start = text.length();
        text.append(String.valueOf(online_count));
        text.setSpan(new StyleSpan(Typeface.BOLD), online_start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final int offline_start = text.length();
        text.append(" (").append(String.valueOf(offline_count)).append(")");
        text.setSpan(new ForegroundColorSpan(ChatUI.color(activity, R.color.chat_metadata)), offline_start,
                     text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        heading.setText(text);
        heading.setContentDescription(
                activity.getString(R.string.chat_participants_counts, online_count, offline_count));
    }

    // ------------------------------------------------------------------
    // drawing one row
    // ------------------------------------------------------------------

    private static int dp(Context c, int value)
    {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    /** "Name · abc123": bold name, smaller grey short key (names can be the same). */
    private void bind_name(TextView name_view, Peer peer)
    {
        final Context c = name_view.getContext();
        int name_color = ChatUI.color(c, R.color.chat_text);
        if (peer.self)
        {
            name_color = COLOR_SELF_NAME;
        }
        else if (peer.muted)
        {
            name_color = COLOR_MUTED_NAME;
        }

        final SpannableStringBuilder label = new SpannableStringBuilder(peer.name);
        label.setSpan(new StyleSpan(Typeface.BOLD), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(name_color), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final int key_start = label.length();
        label.append(" · ").append(ChatUI.shortPeerId(peer.pubkey));
        label.setSpan(new ForegroundColorSpan(ChatUI.color(c, R.color.chat_metadata)), key_start, label.length(),
                      Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new RelativeSizeSpan(SMALL_TEXT_SIZE), key_start, label.length(),
                      Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        name_view.setText(label);
    }

    /** Round avatar with the first letter of the name, in the peer color. */
    private void bind_avatar(ImageView avatar_view, Peer peer)
    {
        final Context c = avatar_view.getContext();
        int peer_color = ChatUI.senderColor(c, peer.pubkey);
        if (ChatUI.night(c))
        {
            // the bright dark-mode peer colors are too loud in the panel: dim them
            peer_color = ColorUtils.blendARGB(peer_color, ChatUI.color(c, R.color.chat_surface),
                                              AVATAR_DIM_NIGHT);
        }
        int letter_color = AVATAR_TEXT_DARK;
        if (HelperGeneric.isColorDarkBrightness(peer_color))
        {
            letter_color = Color.WHITE;
        }
        avatar_view.setImageDrawable(
                TextDrawable.builder().beginConfig().textColor(letter_color).bold().endConfig().buildRound(
                        first_letter(peer.name), peer_color));
    }

    private static String first_letter(String name)
    {
        final String trimmed = (name == null) ? "" : name.trim();
        if (trimmed.length() == 0)
        {
            return "?";
        }
        return trimmed.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    /**
     * The role line below the name. Founder and Moderator are filled badges,
     * Observer has a dashed outline, User is plain grey text. An unknown role
     * hides the line. The badge is a normal TextView with a background and an
     * icon on the left (no text spans), so it is always measured correctly.
     */
    private void bind_role(TextView role_view, Peer peer)
    {
        final Context c = role_view.getContext();
        final int grey = ChatUI.color(c, R.color.chat_metadata);

        if (ROLE_FOUNDER.equals(peer.role_char))
        {
            show_badge(role_view, R.string.chat_role_founder, R.drawable.chat_ic_role_founder,
                       ChatUI.color(c, R.color.chat_role_founder_bg), ChatUI.color(c, R.color.chat_role_founder_fg),
                       false);
        }
        else if (ROLE_MODERATOR.equals(peer.role_char))
        {
            show_badge(role_view, R.string.chat_role_moderator, R.drawable.chat_ic_role_moderator,
                       ChatUI.color(c, R.color.chat_role_moderator_bg),
                       ChatUI.color(c, R.color.chat_role_moderator_fg), false);
        }
        else if (ROLE_OBSERVER.equals(peer.role_char))
        {
            show_badge(role_view, R.string.chat_role_observer, R.drawable.chat_ic_role_observer,
                       Color.TRANSPARENT, grey, true);
        }
        else if (ROLE_USER.equals(peer.role_char))
        {
            // plain text, no badge
            role_view.setVisibility(View.VISIBLE);
            role_view.setText(R.string.chat_role_user);
            role_view.setTextColor(grey);
            role_view.setTypeface(Typeface.DEFAULT);
            role_view.setBackground(null);
            role_view.setPadding(0, 0, 0, 0);
            role_view.setCompoundDrawablesRelative(null, null, null, null);
        }
        else
        {
            // role not known: show nothing instead of guessing
            role_view.setVisibility(View.GONE);
        }
    }

    private void show_badge(TextView role_view, int text_res, int icon_res, int fill_color, int text_color,
                            boolean dashed_outline)
    {
        final Context c = role_view.getContext();

        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(c, BADGE_RADIUS_DP));
        background.setColor(fill_color);
        if (dashed_outline)
        {
            background.setStroke(dp(c, BADGE_STROKE_DP), text_color, dp(c, BADGE_DASH_DP),
                                 dp(c, BADGE_DASH_GAP_DP));
        }

        Drawable icon = null;
        try
        {
            icon = ContextCompat.getDrawable(c, icon_res).mutate();
            icon.setTint(text_color);
            icon.setBounds(0, 0, dp(c, BADGE_ICON_DP), dp(c, BADGE_ICON_DP));
        }
        catch (Exception e)
        {
            // no icon is not a problem, the badge still shows the role text
            e.printStackTrace();
        }

        role_view.setVisibility(View.VISIBLE);
        role_view.setText(text_res);
        role_view.setTextColor(text_color);
        if (dashed_outline)
        {
            role_view.setTypeface(Typeface.DEFAULT);
        }
        else
        {
            role_view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        role_view.setBackground(background);
        role_view.setPadding(dp(c, BADGE_PAD_START_DP), dp(c, BADGE_PAD_VERTICAL_DP), dp(c, BADGE_PAD_END_DP),
                             dp(c, BADGE_PAD_VERTICAL_DP));
        role_view.setCompoundDrawablePadding(dp(c, BADGE_ICON_GAP_DP));
        role_view.setCompoundDrawablesRelative(icon, null, null, null);
    }

    /** Round dot on the right: teal = online, faint grey = offline. */
    private void bind_dot(View dot_view, Peer peer)
    {
        final Context c = dot_view.getContext();
        final GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        if (peer.online)
        {
            dot.setColor(ChatUI.color(c, R.color.chat_delivery_direct));
            dot_view.setContentDescription(c.getString(R.string.chat_peer_online));
        }
        else
        {
            dot.setColor(ChatUI.color(c, R.color.chat_ft_track));
            dot_view.setContentDescription(c.getString(R.string.chat_peer_offline));
        }
        dot_view.setBackground(dot);
    }

    // ------------------------------------------------------------------
    // list adapter
    // ------------------------------------------------------------------

    private static class PeerHolder extends RecyclerView.ViewHolder
    {
        final ImageView avatar;
        final TextView name;
        final TextView role;
        final View dot;

        PeerHolder(View item_view)
        {
            super(item_view);
            avatar = item_view.findViewById(R.id.chat_peer_avatar);
            name = item_view.findViewById(R.id.chat_peer_name);
            role = item_view.findViewById(R.id.chat_peer_role);
            dot = item_view.findViewById(R.id.chat_peer_dot);
        }
    }

    private class PeerAdapter extends RecyclerView.Adapter<PeerHolder> implements FastScroller.SectionIndexer
    {
        /** Bubble text of the fast scroller: the first letter of the name. */
        @Override
        public CharSequence getSectionText(int position)
        {
            try
            {
                // the fast scroller can ask for a row that is gone (list got shorter)
                if ((position < 0) || (position >= peers.size()))
                {
                    return "";
                }
                return first_letter(peers.get(position).name);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return "";
        }

        @Override
        public PeerHolder onCreateViewHolder(ViewGroup parent, int view_type)
        {
            final View item_view = LayoutInflater.from(parent.getContext()).inflate(
                    R.layout.chat_peer_panel_item, parent, false);
            return new PeerHolder(item_view);
        }

        @Override
        public void onBindViewHolder(PeerHolder holder, int position)
        {
            try
            {
                final Peer peer = peers.get(position);
                bind_avatar(holder.avatar, peer);
                bind_name(holder.name, peer);
                bind_role(holder.role, peer);
                bind_dot(holder.dot, peer);
                holder.itemView.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        try
                        {
                            if (click_listener != null)
                            {
                                click_listener.on_peer_click(peer.pubkey);
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                });
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        @Override
        public int getItemCount()
        {
            return peers.size();
        }
    }
}
