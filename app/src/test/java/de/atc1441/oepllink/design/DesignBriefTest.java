package de.atc1441.oepllink.design;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.atc1441.oepllink.core.OeplDisplay;

/**
 * The handoff: what somebody - or something - is given when asked to design for one panel.
 * <p>
 * It is a single piece of text that has to stand entirely on its own, because whatever reads
 * it will not have this app, this display or these preferences. If a rule is not in it, the
 * design that comes back will break that rule.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class DesignBriefTest {

    private String brief() {
        final Context context = ApplicationProvider.getApplicationContext();
        final OeplDisplay display = new OeplDisplay("33:61:33:97:18:42", "ATC_971842");
        return DesignBrief.compose(context, DesignData.of(context, display), null);
    }

    @Test
    public void saysWhatThePanelIs() {
        final String text = brief();
        assertTrue("the resolution has to be in it", text.contains("296") || text.contains("x "));
        assertTrue(text.toLowerCase(java.util.Locale.ROOT).contains("pixel"));
    }

    @Test
    public void explainsTheFormatItWantsBack() {
        final String text = brief();
        assertTrue(text.contains("oepl-design/1"));
        assertTrue(text.contains("\"elements\""));
        assertTrue(text.contains("\"type\""));
        // percent, not pixels: the one thing that makes a design work on another panel
        assertTrue(text.contains("percent") || text.contains("Prozent"));
    }

    @Test
    public void listsEveryElementKind() {
        final String text = brief();
        for (final String type : new String[]{DesignSpec.Element.Type.TEXT,
                DesignSpec.Element.Type.BOX, DesignSpec.Element.Type.LINE,
                DesignSpec.Element.Type.ICON, DesignSpec.Element.Type.WEATHER_ICON,
                DesignSpec.Element.Type.IMAGE, DesignSpec.Element.Type.QR,
                DesignSpec.Element.Type.LIST, DesignSpec.Element.Type.BARS}) {
            assertTrue("a design cannot use " + type + " unless the brief names it",
                    text.contains(type));
        }
    }

    @Test
    public void listsEveryVariableThatCanBeWritten() {
        final String text = brief();
        for (final String name : new String[]{"now.time", "weather.temp", "weather.place",
                "weather.d1.max", "display.battery", "event.1.when", "note.1.app",
                "reading.1.value", "phone.battery", "text"}) {
            assertTrue("the brief must name " + name, text.contains("{{" + name + "}}"));
        }
    }

    @Test
    public void saysHowManyColoursTheInkHas() {
        final String text = brief();
        assertTrue(text.contains("accent") || text.contains("Akzent"));
    }

    @Test
    public void doesNotLeakThePhoneOrItsOwner() {
        final String text = brief();
        // what goes out of this app to somewhere else carries a panel and a forecast, and
        // nothing that identifies the person holding the phone
        assertFalse(text.contains("@"));
        assertFalse(text.toLowerCase(java.util.Locale.ROOT).contains("imei"));
        // the tag's own address is a variable a design may use, but its value has no business
        // being in a document whose whole purpose is to be handed to somebody else
        assertFalse("the brief must not carry the display's real address",
                text.contains("33:61:33:97:18:42"));
    }

    @Test
    public void printIt() {
        System.out.println("---- BRIEF ----");
        System.out.println(brief());
        System.out.println("---- END ----");
    }
}
