package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.View;
import android.widget.TextView;

/**
 * The tab strip under the chat header: All / Media / Files / Voice.
 *
 * It only draws the tabs and reports taps. The message list itself is
 * filtered by MessageListFragment (see MessageListFragment.filter_tab).
 */
public class ChatTabs
{
    /** Count value that means "still loading". */
    static final int COUNT_UNKNOWN = -1;

    /** Number of tabs. */
    private static final int TAB_COUNT = 4;

    /** Called when the user taps a tab. */
    public interface Listener
    {
        void on_tab_selected(int tab);
    }

    private final Context context;
    private final TextView[] tab_views = new TextView[TAB_COUNT];
    private final int[] tab_labels = {
            R.string.chat_tab_all, R.string.chat_tab_media, R.string.chat_tab_files, R.string.chat_tab_voice
    };
    private final int[] counts = {COUNT_UNKNOWN, COUNT_UNKNOWN, COUNT_UNKNOWN, COUNT_UNKNOWN};
    private int selected_tab = MessageListFragment.TAB_ALL;

    ChatTabs(View root, final Listener listener)
    {
        this.context = root.getContext();
        tab_views[MessageListFragment.TAB_ALL] = root.findViewById(R.id.chat_tab_all);
        tab_views[MessageListFragment.TAB_MEDIA] = root.findViewById(R.id.chat_tab_media);
        tab_views[MessageListFragment.TAB_FILES] = root.findViewById(R.id.chat_tab_files);
        tab_views[MessageListFragment.TAB_VOICE] = root.findViewById(R.id.chat_tab_voice);

        for (int i = 0; i < TAB_COUNT; i++)
        {
            final int tab = i;
            tab_views[i].setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    listener.on_tab_selected(tab);
                }
            });
        }
        redraw();
    }

    /** Marks one tab as selected. Does not filter anything by itself. */
    void select(int tab)
    {
        if ((tab < 0) || (tab >= TAB_COUNT))
        {
            return;
        }
        selected_tab = tab;
        redraw();
        scroll_to_selected();
    }

    /**
     * With large system text the tabs can be wider than the screen and the
     * bar scrolls sideways: then make sure the selected tab is visible.
     * Never throws.
     */
    private void scroll_to_selected()
    {
        try
        {
            final TextView view = tab_views[selected_tab];
            view.post(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), false);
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

    /** Sets the counts of the Media, Files and Voice tabs. */
    void set_counts(int media, int files, int voice)
    {
        counts[MessageListFragment.TAB_MEDIA] = media;
        counts[MessageListFragment.TAB_FILES] = files;
        counts[MessageListFragment.TAB_VOICE] = voice;
        redraw();
    }

    /** Draws label, count (or loading pill) and selected look of every tab. */
    private void redraw()
    {
        try
        {
            for (int i = 0; i < TAB_COUNT; i++)
            {
                final TextView view = tab_views[i];
                final boolean selected = (i == selected_tab);
                final SpannableStringBuilder text = new SpannableStringBuilder(context.getString(tab_labels[i]));
                if (i != MessageListFragment.TAB_ALL)
                {
                    if (counts[i] == COUNT_UNKNOWN)
                    {
                        text.append(' ');
                        final Drawable pill = context.getDrawable(R.drawable.chat_tab_count_placeholder);
                        pill.setBounds(0, 0, pill.getIntrinsicWidth(), pill.getIntrinsicHeight());
                        final int start = text.length();
                        text.append(' ');
                        text.setSpan(new ImageSpan(pill, ImageSpan.ALIGN_BASELINE), start, text.length(),
                                     Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    else
                    {
                        // the count as a small pill on the same line (the pill brings its own gap)
                        final String count_text = String.valueOf(counts[i]);
                        final int start = text.length();
                        text.append(count_text);
                        text.setSpan(new ChatTabCountSpan(count_text, ChatUI.color(context, selected ?
                                                                                            R.color.info_accent_soft :
                                                                                            R.color.chat_ft_track),
                                                          ChatUI.color(context, selected ? R.color.chat_accent_text :
                                                                                R.color.chat_metadata),
                                                          context.getResources().getDisplayMetrics().density), start,
                                     text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                view.setText(text);
                view.setTextColor(ChatUI.color(context, selected ? R.color.chat_accent_text : R.color.chat_metadata));
                view.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
                view.setBackgroundResource(R.drawable.chat_tab_selected);
                view.getBackground().setAlpha(selected ? 255 : 0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
