package com.pageforge.capture;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;

import java.util.ArrayList;
import java.util.List;

/** Shared, restrained motion language for every PageForge screen. */
final class PageForgeMotion {
    private PageForgeMotion() {}

    static void apply(View root) {
        if (root == null) return;
        bindInteractions(root);
        animateEntrance(root);
    }

    static void refresh(View root) {
        if (root == null) return;
        bindInteractions(root);
        animateEntrance(root);
    }

    private static void bindInteractions(View view) {
        if (view.isClickable() || view.isLongClickable() || view instanceof Button) {
            if (view.getStateListAnimator() == null) {
                StateListAnimator states = new StateListAnimator();
                AnimatorSet pressed = new AnimatorSet();
                pressed.playTogether(
                    ObjectAnimator.ofFloat(view, View.SCALE_X, 0.985f),
                    ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.985f)
                );
                pressed.setDuration(85);
                pressed.setInterpolator(new DecelerateInterpolator());
                AnimatorSet released = new AnimatorSet();
                released.playTogether(
                    ObjectAnimator.ofFloat(view, View.SCALE_X, 1f),
                    ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f)
                );
                released.setDuration(135);
                released.setInterpolator(new DecelerateInterpolator());
                states.addState(new int[]{android.R.attr.state_pressed}, pressed);
                states.addState(new int[]{}, released);
                view.setStateListAnimator(states);
            }
            view.setClickable(true);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                bindInteractions(group.getChildAt(i));
            }
        }
    }

    private static void animateEntrance(View root) {
        List<View> views = new ArrayList<>();
        collect(root, views);
        float distance = 12f * root.getResources().getDisplayMetrics().density;
        long index = 0;
        for (View view : views) {
            if (view.getVisibility() != View.VISIBLE) continue;
            view.animate().cancel();
            view.setAlpha(0f);
            view.setTranslationY(distance);
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(index * 22L, 176L))
                .setDuration(230L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
            index++;
        }
    }

    private static void collect(View view, List<View> output) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            output.add(child);
            collect(child, output);
        }
    }
}
