package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.CardRenderer;
import de.atc1441.oepllink.oepl.OEPLImageCodec;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OeplDemo;

/**
 * Draws the designs the app ships with, on every panel shape, so they can be looked at instead
 * of imagined.
 * <p>
 * The percentage checks next door prove that no box sits on another one. They say nothing about
 * whether the result is worth putting on a wall: whether the big number is actually big, whether
 * two lines that should match in size do, whether a layout meant for a wide panel collapses on a
 * tag stood on end. That is a question for the eye, and the eye needs a picture - so this writes
 * contact sheets into app/build/oepl-designs, the same way the card gallery does for the
 * programmed cards, and the two sets of sheets can be put side by side.
 * <p>
 * The data is the sweep's own: a forecast, a Tuesday's worth of appointments, notifications, a
 * handful of readings. A design judged against an empty calendar is a design judged blank.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class DesignGalleryTest {

    private static final String FOLDER = "designs";
    private static final String ADDRESS = "AA:BB:CC:DD:EE:0F";

    /** Panel shapes, as the card sees them: width, height, colours, columns on the sheet. */
    private static final int[][] SHAPES = {
            {296, 128, 3, 4},    // the most common 2.9" tag
            {384, 184, 4, 3},    // the 3.5" BWRY panel
            {152, 152, 3, 5},    // a small square price tag
            {128, 296, 3, 6},    // the same tag stood on end
            {152, 200, 3, 5},    // a 2.0" tag the tall way round, which is only mildly tall
            {400, 300, 3, 3},    // a 4.2" panel
            {800, 480, 3, 2},    // a large panel
    };

    private DesignData data;

    @Before
    public void setUp() {
        OeplDemo.loadFonts();
        OeplDemo.stress(false);
        final Context context = ApplicationProvider.getApplicationContext();
        Displays.add(context, ADDRESS, "Panel");
        final OeplDisplay display = Displays.byAddress(ADDRESS);
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(ADDRESS);
        prefs.edit()
                .putInt(OEPLPrefs.LAST_BATTERY_MV, 3070)
                .putInt(OEPLPrefs.LAST_PANEL_TEMPERATURE, 21)
                .putString(OEPLPrefs.PREF_CUSTOM_TEXT, "Werkstatt")
                .apply();
        data = new DesignData(context, display, prefs, OeplDemo.weather(), OeplDemo.events(),
                OeplDemo.readings(true, true), OeplDemo.notes(false), 64,
                OeplDemo.headlines(), "Nachrichten", OeplDemo.quotes(), OeplDemo.poll(),
                OeplDemo.pollen());
    }

    @Test
    public void everyBundledDesignGoesOntoAContactSheet() throws Exception {
        final List<DesignSpec> designs = all();
        for (final int[] shape : SHAPES) {
            final int perSheet = Math.max(shape[3],
                    shape[3] * (int) Math.max(2, Math.min(6, 2400 / shape[1])));
            int sheet = 1;
            for (int from = 0; from < designs.size(); from += perSheet, sheet++) {
                final List<DesignSpec> page =
                        designs.subList(from, Math.min(designs.size(), from + perSheet));
                write(contactSheet(page, shape), String.format("designs_%dx%d_%d.png",
                        shape[0], shape[1], sheet));
            }
        }
    }

    /**
     * A design that draws next to nothing, or one that floods the panel, is broken however
     * neatly its boxes are arranged. The picture design is let off the ceiling: a photograph
     * may well cover the panel.
     */
    @Test
    public void everyBundledDesignPutsAReadableAmountOfInkOnEveryPanel() {
        final StringBuilder bad = new StringBuilder();
        for (final int[] shape : SHAPES) {
            for (final DesignSpec design : all()) {
                final Bitmap card = draw(design, shape);
                final int[] pixels = new int[shape[0] * shape[1]];
                card.getPixels(pixels, 0, shape[0], 0, 0, shape[0], shape[1]);
                int ink = 0;
                for (final int pixel : pixels) {
                    if ((pixel & 0xffffff) != 0xffffff) {
                        ink++;
                    }
                }
                final float share = ink / (float) pixels.length;
                final float ceiling = design.id.contains("photo") ? 1f : 0.72f;
                if (share < 0.012f || share > ceiling) {
                    bad.append(String.format("%s at %dx%d: %.1f%% ink%n", design.id,
                            shape[0], shape[1], share * 100f));
                }
            }
        }
        assertEquals("unreadable amount of ink:\n" + bad, 0, bad.length());
    }

    /**
     * Every kind of element, one to a card, drawn at every panel shape.
     * <p>
     * A kind that draws nothing is the one failure the overlap checks and the ink share of a
     * whole design cannot see: a clock whose hands are off the face, a chart with no series,
     * a bar that never fills. Each is given a card of its own and has to put ink on it. The
     * picture is let off, because a test machine has no picture to show.
     */
    @Test
    public void everyKindOfElementDrawsSomething() {
        final StringBuilder bad = new StringBuilder();
        final int[][] shapes = {{296, 128, 3, 4}, {152, 200, 3, 4}, {400, 300, 3, 4}};
        for (final int[] shape : shapes) {
            for (final DesignSpec design : oneOfEachKind()) {
                if (design.id.contains("image")) {
                    continue;
                }
                final Bitmap card = draw(design, shape);
                final int[] pixels = new int[shape[0] * shape[1]];
                card.getPixels(pixels, 0, shape[0], 0, 0, shape[0], shape[1]);
                int ink = 0;
                for (final int pixel : pixels) {
                    if ((pixel & 0xffffff) != 0xffffff) {
                        ink++;
                    }
                }
                if (ink < 12) {
                    bad.append(design.id).append(" at ").append(shape[0]).append('x')
                            .append(shape[1]).append(" drew ").append(ink)
                            .append(" pixels\n");
                }
            }
        }
        assertEquals("a kind of element that draws nothing:\n" + bad, 0, bad.length());
    }

    /** And the same cards onto a sheet, so the new kinds can be looked at. */
    @Test
    public void everyKindGoesOntoAContactSheet() throws Exception {
        for (final int[] shape : new int[][]{{296, 128, 3, 4}, {152, 200, 3, 5}}) {
            write(contactSheet(oneOfEachKind(), shape),
                    String.format("kinds_%dx%d.png", shape[0], shape[1]));
        }
    }

    /** One design per kind, each filling most of the panel so it can be seen. */
    private List<DesignSpec> oneOfEachKind() {
        final List<DesignSpec> designs = new ArrayList<>();
        for (final String kind : DesignSpec.Element.Type.ALL) {
            final DesignSpec design = new DesignSpec();
            design.id = "kind_" + kind;
            design.name = kind;
            final DesignSpec.Element e = new DesignSpec.Element();
            e.type = kind;
            e.x = 6;
            e.y = 10;
            e.w = 88;
            e.h = 76;
            e.stroke = 1.2f;
            switch (kind) {
                case DesignSpec.Element.Type.TEXT:
                    e.text = "{{weather.tempRound}}";
                    break;
                case DesignSpec.Element.Type.QR:
                    e.text = "https://example.org";
                    break;
                case DesignSpec.Element.Type.ICON:
                    e.icon = "battery";
                    break;
                case DesignSpec.Element.Type.LIST:
                    e.source = "calendar";
                    e.rows = 3;
                    break;
                case DesignSpec.Element.Type.PROGRESS:
                    e.text = "{{display.battery}}";
                    e.h = 20;
                    break;
                case DesignSpec.Element.Type.CHART:
                    e.source = "hours.temp";
                    e.rows = 12;
                    e.fill = false;
                    break;
                default:
                    break;
            }
            design.elements.add(e);
            designs.add(design);
        }
        return designs;
    }

    // ------------------------------------------------------------------ the plumbing

    private List<DesignSpec> all() {
        final List<DesignSpec> designs = new ArrayList<>();
        try {
            final String[] files = ApplicationProvider.<Context>getApplicationContext()
                    .getAssets().list(FOLDER);
            for (final String file : files == null ? new String[0] : files) {
                if (file.endsWith(".json")) {
                    designs.add(DesignSpec.fromJson(raw(file)));
                }
            }
        } catch (final Exception e) {
            throw new AssertionError("the designs folder should be in the assets", e);
        }
        return designs;
    }

    private static String raw(final String file) throws Exception {
        try (InputStream in = ApplicationProvider.<Context>getApplicationContext()
                .getAssets().open(FOLDER + "/" + file)) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) > 0) {
                out.write(chunk, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** One design the way it reaches the panel, quantiser and all. */
    private Bitmap draw(final DesignSpec design, final int[] shape) {
        final CardRenderer.Options opt = new CardRenderer.Options();
        opt.accent = shape[2] > 2 ? OEPLImageCodec.RED : OEPLImageCodec.BLACK;
        opt.batteryMillivolts = 3070;
        opt.panelTemperature = 21;
        data.panelWidth = shape[0];
        data.panelHeight = shape[1];
        data.panelColors = shape[2];

        final Bitmap card = new CardRenderer(opt)
                .render(shape[0], shape[1], 0, new DesignCard(design, data));
        final int[] pixels = OEPLImageCodec.pixelsOf(card);
        OEPLImageCodec.quantize(pixels, OEPLImageCodec.palette(shape[2], false));
        card.setPixels(pixels, 0, shape[0], 0, 0, shape[0], shape[1]);
        return card;
    }

    private Bitmap contactSheet(final List<DesignSpec> designs, final int[] shape) {
        final int w = shape[0];
        final int h = shape[1];
        final int cols = shape[3];
        final int label = 16;
        final int gap = 6;
        final int rows = (designs.size() + cols - 1) / cols;

        final Bitmap sheet = Bitmap.createBitmap(cols * (w + gap) + gap,
                rows * (h + label + gap) + gap, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(sheet);
        canvas.drawColor(0xff606060);

        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xffffffff);
        text.setTextSize(12f);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        final Paint border = new Paint();
        border.setColor(0xff00c0ff);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1f);

        for (int i = 0; i < designs.size(); i++) {
            final float x = gap + (i % cols) * (w + gap);
            final float y = gap + (i / cols) * (h + label + gap);
            canvas.drawText(designs.get(i).id, x, y + 12, text);
            canvas.drawBitmap(draw(designs.get(i), shape), x, y + label, null);
            canvas.drawRect(x - 0.5f, y + label - 0.5f, x + w + 0.5f, y + label + h + 0.5f,
                    border);
        }
        return sheet;
    }

    private static void write(final Bitmap b, final String name) throws Exception {
        final File dir = new File("build/oepl-designs");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (FileOutputStream fos = new FileOutputStream(new File(dir, name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
    }
}
