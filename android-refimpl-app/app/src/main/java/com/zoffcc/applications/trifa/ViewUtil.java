package com.zoffcc.applications.trifa;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import android.view.View;
import android.view.animation.Animation;

public class ViewUtil
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_11 = 11;


    @SuppressWarnings("unchecked")
    public static <T extends View> T findById(@NonNull View parent, @IdRes int resId)
    {
        return (T) parent.findViewById(resId);
    }

    public static void animateIn(final @NonNull View view, final @NonNull Animation animation)
    {
        if (view.getVisibility() == View.VISIBLE)
        {
            return;
        }

        view.clearAnimation();
        animation.reset();
        animation.setStartTime(0);
        view.setVisibility(View.VISIBLE);
        view.startAnimation(animation);
    }


    public static void animateOut(final @NonNull View view, final @NonNull Animation animation, final int visibility)
    {
        if (view.getVisibility() == visibility)
        {
            // future.set(true);
        }
        else
        {
            view.clearAnimation();
            animation.reset();
            animation.setStartTime(0);
            animation.setAnimationListener(new Animation.AnimationListener()
            {
                @Override
                public void onAnimationStart(Animation animation)
                {
                }

                @Override
                public void onAnimationRepeat(Animation animation)
                {
                }

                @Override
                public void onAnimationEnd(Animation animation)
                {
                    view.setVisibility(visibility);
                    // future.set(true);
                }
            });
            view.startAnimation(animation);
        }
    }
}
