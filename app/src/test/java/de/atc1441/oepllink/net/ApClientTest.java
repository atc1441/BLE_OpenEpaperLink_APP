package de.atc1441.oepllink.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The access point end, checked against a server that is as strict as the real one.
 * <p>
 * There is no access point to test against here, and the parts of this that can be got wrong
 * are precisely the parts no compiler checks: which order the pieces of a multipart body are
 * in, what the file part is called, whether the address somebody typed turns into a URL. So
 * the test stands one up and reads what actually arrives on the wire.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class ApClientTest {

    private ServerSocket socket;
    private Thread accepting;
    private final List<byte[]> bodies =
            Collections.synchronizedList(new ArrayList<byte[]>());
    private final List<String> contentTypes =
            Collections.synchronizedList(new ArrayList<String>());
    private volatile int status = 200;
    private volatile String tagsJson = "{\"tags\":[]}";

    @Before
    public void start() throws Exception {
        socket = new ServerSocket(0, 0, java.net.InetAddress.getByName("127.0.0.1"));
        accepting = new Thread(() -> {
            while (!socket.isClosed()) {
                try (Socket client = socket.accept()) {
                    serve(client);
                } catch (final Exception e) {
                    return;
                }
            }
        }, "stand-in-access-point");
        accepting.setDaemon(true);
        accepting.start();
    }

    @After
    public void stop() throws Exception {
        socket.close();
        accepting.join(2000);
    }

    /** One request, read by hand so the test sees exactly what went over the wire. */
    private void serve(final Socket client) throws IOException {
        final InputStream in = client.getInputStream();
        final StringBuilder head = new StringBuilder();
        while (!head.toString().endsWith("\r\n\r\n")) {
            final int b = in.read();
            if (b < 0) {
                return;
            }
            head.append((char) b);
        }
        final String request = head.toString();
        final String path = request.split(" ")[1];
        int length = 0;
        String contentType = null;
        for (final String line : request.split("\r\n")) {
            final String lower = line.toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("content-length:")) {
                length = Integer.parseInt(line.substring(15).trim());
            } else if (lower.startsWith("content-type:")) {
                contentType = line.substring(13).trim();
            }
        }
        final byte[] body = new byte[length];
        int read = 0;
        while (read < length) {
            final int got = in.read(body, read, length - read);
            if (got < 0) {
                break;
            }
            read += got;
        }

        int code = 200;
        String answer = "Ok";
        if (path.startsWith("/sysinfo")) {
            answer = "{\"alias\":\"Flur\",\"buildversion\":\"0276\","
                    + "\"buildtime\":\"2026-12-01\",\"env\":\"test\"}";
        } else if (path.startsWith("/get_db")) {
            answer = tagsJson;
        } else if (path.startsWith("/tagtypes/")) {
            answer = "{\"name\":\"2.9\",\"width\":296,\"height\":128,\"rotatebuffer\":0,"
                    + "\"colortable\":{\"white\":[255,255,255],\"black\":[0,0,0]}}";
        } else if (path.startsWith("/imgupload")) {
            contentTypes.add(contentType);
            bodies.add(body);
            code = status;
            answer = status == 200 ? "Ok" : "no";
        } else {
            code = 404;
            answer = "no";
        }
        final byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
        final OutputStream out = client.getOutputStream();
        out.write(("HTTP/1.1 " + code + " x\r\nContent-Type: application/json\r\n"
                + "Content-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.flush();
    }

    private ApClient client() {
        return new ApClient("127.0.0.1:" + socket.getLocalPort());
    }

    private static Bitmap card() {
        final Bitmap bitmap = Bitmap.createBitmap(296, 128, Bitmap.Config.ARGB_8888);
        new Canvas(bitmap).drawColor(Color.WHITE);
        return bitmap;
    }

    // ------------------------------------------------------------------ the address

    @Test
    public void anAddressIsEnough() {
        assertEquals("http://192.168.1.40", ApClient.normalise("192.168.1.40"));
        assertEquals("http://openepaperlink.local",
                ApClient.normalise("openepaperlink.local/"));
        assertEquals("http://192.168.1.40:8080", ApClient.normalise(" 192.168.1.40:8080 "));
        assertEquals("https://epaper.example", ApClient.normalise("https://epaper.example/"));
        assertEquals("", ApClient.normalise(null));
        assertFalse(new ApClient("").configured());
    }

    @Test
    public void anAddressWithAPrefixOfItsOwnIsNotABluetoothOne() {
        assertTrue(ApTransport.isAccessPoint("ap:0000021EA1B2C3D4"));
        assertFalse(ApTransport.isAccessPoint("AC:DE:48:00:18:42"));
        assertEquals("0000021EA1B2C3D4", ApTransport.macOf("ap:0000021EA1B2C3D4"));
        assertEquals("ap:0000021EA1B2C3D4", ApTransport.addressOf("0000021ea1b2c3d4"));
    }

    // ------------------------------------------------------------------ reading

    @Test
    public void readsWhatTheAccessPointIs() {
        final ApClient.Info info = client().info();
        assertEquals("Flur", info.alias);
        assertEquals("0276", info.version);
    }

    @Test
    public void readsTheTags() {
        tagsJson = "{\"tags\":[{\"mac\":\"0000021EA1B2C3D4\",\"alias\":\"Kueche\",\"hwType\":1,"
                + "\"batteryMv\":2850,\"RSSI\":-62,\"lastseen\":1766850000,\"ver\":\"1A\"}]}";
        final List<ApClient.Tag> tags = client().tags();
        assertEquals(1, tags.size());
        assertEquals("0000021EA1B2C3D4", tags.get(0).mac);
        assertEquals("Kueche", tags.get(0).label());
        assertEquals(1, tags.get(0).hardwareType);
        assertEquals(2850, tags.get(0).batteryMillivolts);
    }

    @Test
    public void aTagWithNoAliasIsCalledByItsAddress() {
        tagsJson = "{\"tags\":[{\"mac\":\"0000021EDEADBEEF\",\"alias\":\"  \",\"hwType\":1}]}";
        assertEquals("0000021EDEADBEEF", client().tags().get(0).label());
    }

    @Test
    public void readsTheSizeOfAType() {
        final int[] panel = client().panelOf(1);
        assertEquals(296, panel[0]);
        assertEquals(128, panel[1]);
        assertEquals(2, panel[2]);
    }

    // ------------------------------------------------------------------ pushing

    @Test
    public void sendsAJpegWithTheFieldsInFront() {
        assertTrue(client().upload("0000021EA1B2C3D4", card()).ok);
        assertEquals(1, bodies.size());
        final String body = new String(bodies.get(0), StandardCharsets.ISO_8859_1);

        // the file is called "file", and it is a JPEG
        assertTrue(body.contains("name=\"file\"; filename="));
        assertTrue(body.contains("Content-Type: image/jpeg"));
        assertTrue("the picture itself must be a JPEG",
                body.contains("\uFFFD\uFFFD\uFFFD") || body.contains("\u00ff\u00d8\u00ff"));

        // and every ordinary field comes BEFORE it, because that is where it is read
        final int file = body.indexOf("name=\"file\"");
        for (final String field : new String[]{"mac", "dither", "contentmode"}) {
            final int at = body.indexOf("name=\"" + field + "\"");
            assertTrue(field + " must be in the body", at >= 0);
            assertTrue(field + " must come before the file part", at < file);
        }
        assertTrue(body.contains("0000021EA1B2C3D4"));
        // dithering off: the card is already flat, and dithering it again shakes every edge
        assertTrue(body.contains("name=\"dither\"\r\n\r\n0"));
        assertTrue(contentTypes.get(0).startsWith("multipart/form-data; boundary="));
    }

    @Test
    public void aRefusalIsReportedRatherThanSwallowed() {
        status = 409;
        final ApClient.Result result = client().upload("0000021EA1B2C3D4", card());
        assertFalse(result.ok);
        assertEquals(409, result.status);
    }

    @Test
    public void withNoAddressNothingIsSentAtAll() {
        assertFalse(new ApClient("").upload("0000021EA1B2C3D4", card()).ok);
        assertEquals(0, bodies.size());
    }

    // ------------------------------------------------------------------ plumbing

}
