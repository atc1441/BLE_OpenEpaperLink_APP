package de.atc1441.oepllink.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.design.DesignNeeds;

/**
 * Says what the design that was just chosen is still waiting for, and offers the one tap that
 * ends the wait.
 * <p>
 * Shown after the choice rather than before it, because the choice is not wrong: the design is
 * on the panel either way, and a person who only wants the clock out of it should not have to
 * answer a question about the weather first. So this is a notice and never a gate - it names
 * what will be empty, offers the screen that fills it, and goes away.
 * <p>
 * Nothing is shown when nothing is missing, which on a phone that has been set up for a while
 * is almost always.
 */
final class DesignNeedsNotice {

    private DesignNeedsNotice() {
    }

    /**
     * Tells the person what this content still wants, if anything.
     *
     * @param name    what the chosen design is called, for the heading
     * @return whether there was anything to say
     */
    static boolean tell(final Activity activity, @Nullable final OeplDisplay display,
                        final String content, final String name) {
        return tell(activity, display, content, name, null);
    }

    /**
     * The same, for a screen that was about to close: it stays open behind the notice and
     * closes once the notice is gone.
     *
     * @param afterwards run when the notice is dismissed, however it was dismissed
     */
    static boolean tell(final Activity activity, @Nullable final OeplDisplay display,
                        final String content, final String name,
                        @Nullable final Runnable afterwards) {
        if (display == null || activity.isFinishing() || SamplePanel.is(display)) {
            return false;
        }
        final String address = display.getAddress();
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final List<DesignNeeds.Need> missing =
                DesignNeeds.missing(activity, prefs, content);
        if (missing.isEmpty()) {
            return false;
        }

        final int pad = Math.round(activity.getResources().getDisplayMetrics().density * 20);
        final LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(pad, pad / 3, pad, 0);

        final TextView body = new TextView(activity);
        body.setText(R.string.needs_body);
        body.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        column.addView(body);

        final NestedScrollView scroll = new NestedScrollView(activity);
        scroll.addView(column);
        final androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.needs_title, name))
                .setView(scroll)
                .setNegativeButton(R.string.needs_later, null)
                .create();

        for (final DesignNeeds.Need need : missing) {
            final TextView says = new TextView(activity);
            says.setText(explains(need));
            says.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            says.setPadding(0, pad / 2, 0, 0);
            column.addView(says);

            final MaterialButton button = new MaterialButton(activity, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            button.setText(fixes(need));
            button.setOnClickListener(clicked -> {
                dialog.dismiss();
                fix(activity, need, address);
            });
            final LinearLayout.LayoutParams where = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            where.gravity = Gravity.END;
            button.setLayoutParams(where);
            column.addView(button);
        }
        if (afterwards != null) {
            dialog.setOnDismissListener(gone -> afterwards.run());
        }
        dialog.show();
        return true;
    }

    private static int explains(final DesignNeeds.Need need) {
        switch (need) {
            case PLACE: return R.string.needs_place;
            case CALENDAR: return R.string.needs_calendar;
            case NOTIFICATIONS: return R.string.needs_notifications;
            case PICTURE:
            default: return R.string.needs_picture;
        }
    }

    private static int fixes(final DesignNeeds.Need need) {
        switch (need) {
            case PLACE: return R.string.needs_place_fix;
            case CALENDAR: return R.string.needs_calendar_fix;
            case NOTIFICATIONS: return R.string.needs_notifications_fix;
            case PICTURE:
            default: return R.string.needs_picture_fix;
        }
    }

    /**
     * The one tap. The two that are a permission are asked for here and now; the two that are a
     * setting open the screen that holds it, for this display.
     */
    private static void fix(final Activity activity, final DesignNeeds.Need need,
                            final String address) {
        switch (need) {
            case PLACE:
                open(activity, OEPLLocationActivity.class, address);
                break;
            case CALENDAR:
                Permissions.askForCalendar(activity);
                break;
            case NOTIFICATIONS:
                Permissions.openNotificationAccess(activity);
                break;
            case PICTURE:
            default:
                open(activity, OEPLImageActivity.class, address);
                break;
        }
    }

    private static void open(final Activity activity, final Class<?> target,
                             final String address) {
        activity.startActivity(new Intent(activity, target)
                .putExtra(BaseActivity.EXTRA_ADDRESS, address));
    }
}
