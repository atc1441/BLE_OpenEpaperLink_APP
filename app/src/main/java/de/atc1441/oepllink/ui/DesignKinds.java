package de.atc1441.oepllink.ui;

import android.content.Context;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.design.DesignSpec;

/**
 * What each kind of element is called and what it is for, in one place.
 * <p>
 * The editor needs the same two sentences three times over - in the list of elements, in the
 * menu that adds one, and in the title of the sheet that edits it - and a kind that is named
 * in one place and not in the others is how "bars" ends up on screen as the word "bars".
 */
final class DesignKinds {

    private DesignKinds() {
    }

    /** The kinds the editor offers, in the order it offers them. */
    static String[] all() {
        return DesignSpec.Element.Type.ALL;
    }

    static String name(final Context context, final String type) {
        final int res = nameRes(type);
        return res == 0 ? type : context.getString(res);
    }

    static String about(final Context context, final String type) {
        final int res = aboutRes(type);
        return res == 0 ? "" : context.getString(res);
    }

    /** What a new element of this kind starts as, so it is visible and sensible at once. */
    static DesignSpec.Element starter(final String type) {
        final DesignSpec.Element element = new DesignSpec.Element();
        element.type = type;
        element.x = 5;
        element.y = 30;
        element.w = 60;
        element.h = 25;
        switch (type) {
            case DesignSpec.Element.Type.TEXT:
                element.text = "{{weather.temp}}";
                break;
            case DesignSpec.Element.Type.QR:
                element.text = "https://";
                break;
            case DesignSpec.Element.Type.LIST:
                element.source = "calendar";
                break;
            case DesignSpec.Element.Type.ICON:
                element.icon = "clock";
                break;
            case DesignSpec.Element.Type.PROGRESS:
                element.text = "{{display.battery}}";
                element.h = 8;
                element.stroke = 1f;
                break;
            case DesignSpec.Element.Type.CHART:
                element.source = "hours.temp";
                element.rows = 12;
                element.fill = false;
                element.stroke = 1f;
                break;
            case DesignSpec.Element.Type.POLLEN:
                element.x = 4;
                element.y = 24;
                element.w = 92;
                element.h = 68;
                element.rows = 4;
                break;
            case DesignSpec.Element.Type.CLOCK:
            case DesignSpec.Element.Type.MOON:
            case DesignSpec.Element.Type.CIRCLE:
                element.w = 30;
                element.h = 40;
                element.stroke = 1f;
                break;
            default:
                break;
        }
        return element;
    }

    private static int nameRes(final String type) {
        switch (type) {
            case DesignSpec.Element.Type.TEXT: return R.string.editor_text;
            case DesignSpec.Element.Type.BOX: return R.string.editor_box;
            case DesignSpec.Element.Type.LINE: return R.string.editor_line;
            case DesignSpec.Element.Type.CIRCLE: return R.string.editor_circle;
            case DesignSpec.Element.Type.ICON: return R.string.editor_icon;
            case DesignSpec.Element.Type.WEATHER_ICON: return R.string.editor_weather_icon;
            case DesignSpec.Element.Type.IMAGE: return R.string.editor_image;
            case DesignSpec.Element.Type.QR: return R.string.editor_qr;
            case DesignSpec.Element.Type.LIST: return R.string.editor_list;
            case DesignSpec.Element.Type.BARS: return R.string.editor_bars;
            case DesignSpec.Element.Type.PROGRESS: return R.string.editor_progress;
            case DesignSpec.Element.Type.CHART: return R.string.editor_chart;
            case DesignSpec.Element.Type.POLLEN: return R.string.editor_pollen;
            case DesignSpec.Element.Type.CLOCK: return R.string.editor_clock;
            case DesignSpec.Element.Type.MOON: return R.string.editor_moon;
            default: return 0;
        }
    }

    private static int aboutRes(final String type) {
        switch (type) {
            case DesignSpec.Element.Type.TEXT: return R.string.editor_about_text;
            case DesignSpec.Element.Type.BOX: return R.string.editor_about_box;
            case DesignSpec.Element.Type.LINE: return R.string.editor_about_line;
            case DesignSpec.Element.Type.CIRCLE: return R.string.editor_about_circle;
            case DesignSpec.Element.Type.ICON: return R.string.editor_about_icon;
            case DesignSpec.Element.Type.WEATHER_ICON: return R.string.editor_about_weather_icon;
            case DesignSpec.Element.Type.IMAGE: return R.string.editor_about_image;
            case DesignSpec.Element.Type.QR: return R.string.editor_about_qr;
            case DesignSpec.Element.Type.LIST: return R.string.editor_about_list;
            case DesignSpec.Element.Type.BARS: return R.string.editor_about_bars;
            case DesignSpec.Element.Type.PROGRESS: return R.string.editor_about_progress;
            case DesignSpec.Element.Type.CHART: return R.string.editor_about_chart;
            case DesignSpec.Element.Type.POLLEN: return R.string.editor_about_pollen;
            case DesignSpec.Element.Type.CLOCK: return R.string.editor_about_clock;
            case DesignSpec.Element.Type.MOON: return R.string.editor_about_moon;
            default: return 0;
        }
    }
}
