package de.atc1441.oepllink.ble;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.CalendarReader;
import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.Strings;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.CardContentFactory;
import de.atc1441.oepllink.oepl.CardMaker;
import de.atc1441.oepllink.oepl.CardRenderer;
import de.atc1441.oepllink.oepl.OEPLActions;
import de.atc1441.oepllink.oepl.OEPLContentSync;
import de.atc1441.oepllink.oepl.OEPLDisplayConfig;
import de.atc1441.oepllink.oepl.OEPLEventLog;
import de.atc1441.oepllink.oepl.OEPLFirmware;
import de.atc1441.oepllink.oepl.OEPLImageCodec;
import de.atc1441.oepllink.oepl.OEPLImageSource;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLProtocol;
import de.atc1441.oepllink.oepl.OEPLQuietHours;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;
import de.atc1441.oepllink.oepl.OpenMeteoClient;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;
import de.atc1441.oepllink.oepl.card.OeplRssClient;
import de.atc1441.oepllink.oepl.content.CardContent;
import de.atc1441.oepllink.service.TransferNotice;
import de.atc1441.oepllink.service.UpdateScheduler;

/**
 * One conversation with one display, from the link coming up to the link being dropped again.
 * <p>
 * Unlike a watch, this device costs a lot of battery while a connection is up, so it is never
 * held open: {@link UpdateScheduler} brings the link up when there is something new to show, the
 * picture is pushed compressed, and the link is dropped again as soon as the tag acknowledges it.
 * Everything the panel reports passively - battery, temperature, firmware - is taken from the
 * advertisement instead, which costs no connection at all.
 * <p>
 * A connection is spent on one thing. A firmware takes the link for minutes, a restart ends it
 * from the display's side, a picture is one transfer: putting two of those on one link is how a
 * transfer ends up broken off halfway and counted as a display that went quiet.
 */
public class TagSession implements BleLink.Listener {
    private static final Logger LOG = LoggerFactory.getLogger(TagSession.class);

    /** Rendering and deflating must not block the Bluetooth thread. */
    private final ScheduledExecutorService worker =
            Executors.newSingleThreadScheduledExecutor(r -> {
                final Thread t = new Thread(r, "oepl-render");
                t.setDaemon(true);
                return t;
            });

    /** How long replies are gathered before the picture they asked for is drawn. */
    private static final long SETTLE_MILLIS = 250L;
    /**
     * And how long a picture waits for the hardware read when only the settings blob has
     * answered so far.
     * <p>
     * The two answers do not always describe the panel the same way round, and the hardware read
     * is the one the firmware drives the panel with - which is why it overrides the other. It is
     * asked for 150 ms behind the settings read, so a picture drawn a quarter of a second after
     * that reply could go out packed the way the settings blob said, and a buffer packed to the
     * wrong row length is what the display shows lying on its side.
     */
    private static final long HARDWARE_READ_MILLIS = 1200L;
    /** How long a connection may go without finishing a transfer before it is given up on. */
    private static final long WATCHDOG_MILLIS = 75_000L;
    /**
     * How long the display is left alone after a firmware has been written, before the card is
     * put back on it. The tag restarts into the new firmware, brings its panel up and starts
     * advertising again, none of which it can do while being talked to.
     */
    private static final long FIRMWARE_SETTLE_MILLIS = 60_000L;

    /**
     * How long a firmware transfer waits after the link comes up before it says a word.
     * <p>
     * Long enough for both sides to finish agreeing on the connection parameters - see the
     * note where it is used. Eight seconds is well clear of the six the agreement takes here,
     * and it is paid once per attempt against a transfer that runs for twenty.
     */
    private static final long SETTLE_BEFORE_FIRMWARE_MILLIS = 8_000L;

    private final Context context;
    private final OeplDisplay display;
    private final String address;
    private final BleLink link;

    /**
     * The panel, as the display last described it. It is written on the Bluetooth thread as the
     * two configuration replies come in and read on the render thread, hence volatile - and
     * hence a picture takes one snapshot of it and is built from that alone. A geometry that
     * moved between the drawing and the packing means a buffer packed to the wrong row length,
     * which the panel shows as a picture lying on its side.
     */
    private volatile OEPLDisplayConfig config;

    private byte[] payload;
    private byte[] blockData;
    private int blockCount = -1;
    private int currentBlock = -1;
    private int currentChunk = -1;
    private long pendingCrc;
    private boolean transferIsFirmware;
    /** Set while the user explicitly pushed something, which must not be skipped as unchanged. */
    private volatile boolean forced;
    /** Whether this connection has already been written down as contact. */
    private boolean contactNoted;
    /** True while a configuration read the user asked for is outstanding. */
    private volatile boolean configReadRequested;
    /** Set once this display has been told to go quiet, so nothing else is offered to it. */
    private boolean goingToSleep;
    /** Set while this connection exists to carry a command rather than a picture. */
    private boolean commandSession;
    /** Whether the hang-up after a command has already happened. */
    private boolean commandSessionOver;
    /** What this connection was asked to carry, while an answer to it is still outstanding. */
    @Nullable
    private String awaitedCommand;
    private boolean commandAcknowledged;
    /** Set when the command makes the display leave by itself, so we must not pull the link. */
    private boolean commandEndsConnection;

    private ScheduledFuture<?> pendingPush;
    private ScheduledFuture<?> watchdog;
    private boolean progressShown;
    private volatile boolean stopped;

    /** When the running transfer started, so the overview can report how long it took. */
    private long transferStarted;
    /** Size of the uncompressed planes, for the compression ratio in the overview. */
    private int transferRawBytes;

    TagSession(final Context context, final OeplDisplay display) {
        this.context = context.getApplicationContext();
        this.display = display;
        this.address = display.getAddress();
        this.link = new BleLink(this.context, address, OEPLProtocol.UUID_SERVICE,
                OEPLProtocol.UUID_CHARACTERISTIC, this);
    }

    public String getAddress() {
        return address;
    }

    public boolean isAlive() {
        return !stopped && link.isAlive();
    }

    public boolean isReady() {
        return !stopped && link.isReady();
    }

    void start() {
        display.setState(OeplDisplay.State.CONNECTING);
        display.sendDeviceUpdateIntent(context);
        armWatchdog();
        link.connect();
    }

    /** Asks for the link to be dropped; what is already in the queue is abandoned. */
    public void stop() {
        link.close();
    }

    /** Lets the user push a picture or a firmware over a link that is already up. */
    public void installFile(final Uri uri) {
        worker.execute(() -> install(uri));
    }

    /**
     * Carries out, over a link that is already up, what the display was asked for while it was
     * out of reach. A transfer that happens to be running is given up on: what it is given up
     * for outlives it, while a picture is one connection's worth of work.
     */
    public void carryOutNow(final boolean firmware) {
        worker.execute(() -> {
            synchronized (this) {
                if (payload != null) {
                    LOG.info("giving up the running transfer to {} for a command", address);
                    payload = null;
                    blockData = null;
                    blockCount = -1;
                    clearProgress();
                }
                commandSession = true;
                commandSessionOver = !firmware ? false : true;
                commandEndsConnection = false;
            }
            if (firmware) {
                startArmedFirmware();
            } else {
                performPendingActions();
            }
        });
    }

    /** Asks the display to describe its hardware again. */
    public void requestConfigurationRead() {
        configReadRequested = true;
        askWhatItIs();
    }

    // ------------------------------------------------------------------ the link's life

    @Override
    public void onReady(final BleLink ready) {
        display.setState(OeplDisplay.State.INITIALIZED);
        display.sendDeviceUpdateIntent(context);
        armWatchdog();
        commandSession = false;
        goingToSleep = false;
        commandEndsConnection = false;
        awaitedCommand = null;
        contactNoted = false;

        final SharedPreferences own = App.getDeviceSpecificSharedPrefs(address);

        // The commands come first, and that order is the way out of a firmware that will not go
        // through. A firmware takes the whole link for minutes, so while one is noted down
        // nothing else happens on a connection - which meant that a display stuck on a firmware
        // could not be restarted, blinked at or drawn on, and the one thing that might clear the
        // jam was the one thing that could not be asked for. A restart is three bytes and the
        // connection is over with; the firmware gets the next one.
        if (OEPLActions.pending(own)) {
            commandSession = true;
            commandSessionOver = false;
            performPendingActions();
            return;
        }
        if (firmwareWorthTrying(own) && OEPLFirmware.wantsRestartFirst(own)) {
            // The display is restarted before it is offered the same firmware again, because a
            // transfer that went wrong once leaves it asking for parts that no longer line up
            // with the file, and it will go on asking for them for ever. A restart clears that;
            // the firmware itself is untouched by it, and the file is offered again a minute
            // later. See OEPLFirmware.wantsRestartFirst.
            OEPLFirmware.notedRestart(address);
            OEPLActions.arm(own, OEPLActions.REBOOT);
            commandSession = true;
            commandSessionOver = false;
            performPendingActions();
            UpdateScheduler.requestRestore(context, address, FIRMWARE_SETTLE_MILLIS);
            return;
        }
        if (firmwareWorthTrying(own)) {
            commandSession = true;
            commandSessionOver = true; // the transfer itself ends this connection
            worker.execute(this::startArmedFirmware);
            return;
        }

        OEPLEventLog.note(address, OEPLEventLog.LINK,
                "on the line, asking what it is and what it shows");
        askWhatItIs();

        // ...and if neither question is answered in a way we can use, the catalogue answers
        // instead. Not every firmware implements the configuration commands - the two that
        // matter for a picture are the transfer ones - and a display that connects but is never
        // sent anything is the worst of both worlds.
        worker.schedule(this::drawFromCatalogueIfSilent, 4, TimeUnit.SECONDS);
    }

    /** The four questions a fresh connection asks, in the order their answers are wanted. */
    private void askWhatItIs() {
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_GET_INFOS));
        link.pause(150);
        // the hardware description is the authoritative source for geometry and colour count
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_READ_DYNAMIC_TYPE));
        link.pause(150);
        // And what is actually on the panel. The phone remembers the picture it last got
        // through, and skips the transfer when the freshly rendered one is identical - which is
        // the right thing to do right up until the display restarts and draws its own screen
        // over it. Asking costs one frame on a connection that is open anyway, and an older
        // firmware that does not know the command answers that it does not and changes nothing.
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_GET_IMG_VER));
        link.pause(150);
        // And what it is running. The firmware version is in the advertisement too, but an
        // advertisement is only read when the phone happens to be listening - so a display that
        // was given a new firmware kept being listed under the old one.
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_GET_SYSINFO));
    }

    @Override
    public void onGone(final int status) {
        stopped = true;
        display.setState(OeplDisplay.State.NOT_CONNECTED);
        display.unsetBusyTask();
        display.sendDeviceUpdateIntent(context);
        cancelWatchdog();
        clearProgress();
        if (pendingPush != null) {
            pendingPush.cancel(false);
        }
        synchronized (this) {
            if (payload != null) {
                // a link that drops halfway through never reaches finishTransfer
                LOG.info("the link to {} went away with a transfer running", address);
                OEPLEventLog.note(address, OEPLEventLog.FAIL, "the link went away mid transfer");
                OEPLStatusStore.recordFailure(address, "link lost mid transfer");
                if (transferIsFirmware) {
                    noteFirmwareOutcome(false, "link lost mid transfer");
                }
                payload = null;
                blockData = null;
                blockCount = -1;
            }
        }
        LinkManager.forget(address, this);
        worker.shutdownNow();
    }

    @Override
    public void onFrame(final byte[] value) {
        if (value.length < 2) {
            return;
        }
        // The one answer that is not a zero byte followed by an opcode: the display saying it has
        // no idea what it was just sent. Worth catching rather than dropping, because the
        // commands were added to the firmware over time and the newest of them simply do not
        // exist on a display that has not been updated - which looks exactly like a button that
        // does nothing.
        if ((value[0] & 0xff) == 0xff && (value[1] & 0xff) == 0xff) {
            refuseCommand();
            return;
        }
        if (value[0] != 0x00) {
            return;
        }
        final int opcode = value[1] & 0xff;
        LOG.debug("{} -> host: {} ({} bytes)", address, opcode, value.length);
        noteContact();

        switch (opcode) {
            case OEPLProtocol.CMD_GET_INFOS:
                handleConfiguration(value);
                break;
            case OEPLProtocol.ACK_DYNAMIC_READ:
                handleDynamicConfiguration(value);
                break;
            case OEPLProtocol.ACK_DEBUG_INFO:
                handleDebugInfo(value);
                break;
            case OEPLProtocol.ACK_IMG_VER:
                handleShownImage(value);
                break;
            case OEPLProtocol.ACK_SYSINFO:
                handleSystemInfo(value);
                break;
            case OEPLProtocol.ACK_COMMAND:
                acknowledgeCommand();
                break;
            case OEPLProtocol.REQUEST_BLOCK:
                startBlock(value);
                break;
            case OEPLProtocol.ACK_BLOCK_PART:
                sendChunk(true);
                break;
            case OEPLProtocol.ERR_BLOCK_PART:
                sendChunk(false);
                break;
            case OEPLProtocol.ACK_TRANSFER:
            case OEPLProtocol.ACK_FIRMWARE_UPDATED:
                finishTransfer(true, false);
                break;
            case OEPLProtocol.ACK_ALREADY_SHOWN:
                finishTransfer(true, true);
                break;
            case OEPLProtocol.ERR_FILE_TOO_BIG: {
                // The display keeps one slot per picture in its own memory and refuses anything
                // that does not fit. How big a picture turns out is a question of what is on it
                // - a drawn card is a few kilobytes, a dithered photograph can be fifty times
                // that - which is why this looks like a transfer that works one time and not the
                // next. The size goes into the message and into the info screen, because without
                // it there is nothing to go on.
                final int kilobytes = (payload == null ? 0 : payload.length) / 1024;
                Notify.toast(context.getString(R.string.oepl_weather_image_too_big)
                        + " (" + kilobytes + " kB)", 5000, Notify.ERROR);
                finishTransfer(false, false, "picture too big, " + kilobytes + " kB");
                break;
            }
            default:
                break;
        }
    }

    // ------------------------------------------------------------------ commands

    /**
     * Carries out whatever the display was asked to do while it was out of reach, and then ends
     * the connection.
     * <p>
     * The hang-up is asked for twice over, once at the end of the queue and once on a timer,
     * because the two commands that make the display leave can take the rest of the queue with
     * them - and a connection nobody ends is a tag held awake and a watchdog that later reports
     * a failure for a command that worked.
     */
    private void performPendingActions() {
        final List<String> actions = OEPLActions.drain(address);
        if (actions.isEmpty()) {
            return;
        }
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        for (final String action : actions) {
            LOG.info("carrying out {} on {}", action, address);
            switch (action) {
                case OEPLActions.BLINK:
                    link.write(OEPLProtocol.command(OEPLProtocol.CMD_SET_LED,
                            OEPLPrefs.takeLedPatternOnce(prefs, address)));
                    break;
                case OEPLActions.REBOOT:
                    link.write(OEPLProtocol.command(OEPLProtocol.CMD_REBOOT));
                    commandEndsConnection = true;
                    break;
                case OEPLActions.SLEEP:
                    // the display stops answering after this, so nothing may follow it
                    link.write(OEPLProtocol.command(OEPLProtocol.CMD_DEEPSLEEP));
                    goingToSleep = true;
                    commandEndsConnection = true;
                    break;
                default:
                    break;
            }
            link.pause(200);
        }
        final String what = actions.size() == 1 ? actions.get(0)
                : android.text.TextUtils.join(", ", actions);
        awaitedCommand = what;
        commandAcknowledged = false;

        if (commandEndsConnection) {
            // A restart and a sleep are the display's own to carry out, and it leaves the
            // connection by doing so. Dropping the link ourselves first is what can hold them
            // up: as long as the connection is up the display's loop runs through without
            // sleeping and acts on the command at once, while a display back on its own goes
            // into the sleep it keeps between two advertisements and only gets round to the
            // command when it next wakes. So the link is left to the display, with a long stop
            // behind it for the case where nothing happens at all.
            worker.schedule(() -> commandSessionOver(what), 10, TimeUnit.SECONDS);
            return;
        }
        // Nothing is ended here. The queue is done with a command as soon as the write has gone
        // out, which is a long way before the display has said anything about it: the answer
        // comes back as a notification, and at a slow connection interval that is hundreds of
        // milliseconds later. Closing the session from inside the queue dropped the link in that
        // gap, so the display carried the command out - the LED really did blink - while the app
        // had already written it off as unanswered. The answer ends the session now, and the
        // stop behind it is there for a display that truly never gives one.
        worker.schedule(() -> commandSessionOver(what), 6, TimeUnit.SECONDS);
    }

    /** The display answering that it has no such command. */
    private synchronized void refuseCommand() {
        if (awaitedCommand == null) {
            LOG.info("{} refused something we sent", address);
            return;
        }
        LOG.warn("{} does not know the command {}", address, awaitedCommand);
        Notify.toast(context.getString(R.string.oepl_tools_unknown_command), 5000, Notify.WARN);
        final String what = awaitedCommand;
        commandAcknowledged = false;
        commandEndsConnection = false; // it is not going anywhere after all
        commandSessionOver = true;
        cancelWatchdog();
        OEPLStatusStore.recordCommand(address, what + " not supported");
        awaitedCommand = null;
        disconnectIfTransient();
    }

    /**
     * The display answering that it took the command. Worth its own handling because it is the
     * only way to tell a command that never arrived from one that arrived and did nothing - a
     * restart in particular is close to invisible from the outside, since the panel keeps the
     * picture it had.
     */
    private synchronized void acknowledgeCommand() {
        if (awaitedCommand == null) {
            return; // an answer to a setting rather than to one of the commands
        }
        commandAcknowledged = true;
        LOG.info("{} took the command: {}", address, awaitedCommand);
        Notify.toast(context.getString(R.string.oepl_tools_acknowledged), 2000, Notify.INFO);
        if (!commandEndsConnection) {
            commandSessionOver(awaitedCommand);
        }
    }

    /**
     * The command has been handed over, so the display is left alone again.
     * <p>
     * Silence is not worth saying anything about. Whether a command is answered at all is a
     * question about the firmware rather than about the command: the characteristic is written
     * to with a response, so a command that got this far was handed over - what is missing when
     * nothing comes back is the confirmation, not the deed.
     */
    private synchronized void commandSessionOver(final String what) {
        if (commandSessionOver) {
            return;
        }
        commandSessionOver = true;
        cancelWatchdog();
        OEPLStatusStore.recordCommand(address,
                commandAcknowledged ? what + " ok" : what + " sent");
        OEPLEventLog.note(address, OEPLEventLog.DID, what,
                commandAcknowledged ? ", confirmed" : ", without a word back");
        if (!commandAcknowledged) {
            LOG.info("{} carried out {} without saying so", address, what);
        }
        awaitedCommand = null;
        // the display was reached, and that is what the schedule is waiting to hear
        UpdateScheduler.noteSuccess(context, address);
        disconnectIfTransient();
    }

    // ------------------------------------------------------------------ firmware

    /**
     * Whether this connection should be spent on the firmware this display was handed - and the
     * place where a firmware that keeps failing is finally let go of.
     * <p>
     * The attempts are counted when a transfer starts rather than when it ends, which is what
     * makes this the right place to read them. A transfer that simply stops never reaches the
     * end where a failure would be noticed, so a note that is only ever examined on the way out
     * would stand in front of every connection for ever. Here it is examined on the way in, and
     * that is what makes it recoverable.
     */
    private boolean firmwareWorthTrying(final SharedPreferences prefs) {
        if (!OEPLFirmware.pending(prefs)) {
            return false;
        }
        if (!OEPLFirmware.exhausted(prefs)) {
            return true;
        }
        LOG.warn("{} did not take the firmware in {} attempts, dropping the note", address,
                OEPLFirmware.MAX_TRIES);
        OEPLFirmware.giveUp(address);
        OEPLStatusStore.recordCommand(address,
                "firmware gave up after " + OEPLFirmware.MAX_TRIES + " tries");
        Notify.toast(context.getString(R.string.oepl_firmware_given_up,
                display.getAliasOrName(), OEPLFirmware.MAX_TRIES), 5000, Notify.WARN);
        // and this connection carries on as an ordinary one, so the card goes back on the panel
        return false;
    }

    /**
     * Writes the firmware this display was handed, if it is still there to be written.
     * <p>
     * The attempt is counted before anything is sent. A display that takes the file and dies
     * halfway through it would otherwise be handed the same two hundred kilobytes on every
     * connection for the rest of the week; after a few goes the note is dropped and the display
     * keeps the firmware it has, which is what it does anyway until a transfer completes.
     */
    private void startArmedFirmware() {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final String uri = OEPLFirmware.armed(prefs);
        if (uri == null) {
            return;
        }
        final int attempt = OEPLFirmware.noteAttempt(address);
        byte[] firmware = null;
        try (InputStream in = new BufferedInputStream(context.getContentResolver()
                .openInputStream(Uri.parse(uri)))) {
            firmware = Files.readAll(in, 262144);
        } catch (final Exception e) {
            LOG.error("could not read the firmware {} for {}", uri, address, e);
        }
        if (firmware == null || !OEPLProtocol.looksLikeFirmware(firmware)) {
            // nothing about this gets better by trying again
            OEPLFirmware.done(address);
            OEPLStatusStore.recordFailure(address, "firmware file unusable");
            disconnectIfTransient();
            return;
        }
        LOG.info("writing {} bytes of firmware to {}, attempt {} of {}",
                firmware.length, address, attempt, OEPLFirmware.MAX_TRIES);
        OEPLEventLog.note(address, OEPLEventLog.SENT, "firmware, ", firmware.length / 1024,
                " kB, attempt ", attempt, " of ", OEPLFirmware.MAX_TRIES);
        transferIsFirmware = true;
        // Let the link settle before the first byte goes out. This is the difference between a
        // firmware that arrives and one that never can, and it took a packet log to see why.
        //
        // A fresh connection starts on the parameters the phone picked: a 30 ms interval and a
        // supervision timeout of five seconds. Over the next few seconds the two sides trade
        // that for something better - the display asks for its own interval, the phone then
        // asks for 11 ms, and the timeout goes up to 32 s. On an ordinary card nobody notices,
        // because the card is sent and done long before any of it matters.
        //
        // A firmware is different. It was being announced in the same breath as the connection,
        // and the display answers an announcement by clearing the flash it is about to be
        // written into - several seconds during which it answers nothing at all, its own
        // parameter negotiation included. So the link stayed on 30 ms with a five second
        // timeout, the file crawled through at about 3 kB/s, and somewhere around forty seconds
        // the link-layer procedure that had been left hanging timed out and took the connection
        // with it. Always at forty seconds, however often it was retried, and 161 kB needs
        // about fifty - so those displays could never finish, and five attempts were five
        // identical failures.
        //
        // Waiting first costs eight seconds and buys the settled link: 11 ms instead of 30, a
        // timeout of 32 s instead of 5, and the whole file through in about twenty seconds.
        //
        // Waiting is all it does. Asking the stack outright for a faster interval was tried
        // here and was worse than doing nothing: the request lands in the middle of the
        // agreement the two sides are already having, and this display answered four chunks
        // and then stopped. Left alone for eight seconds it arrives at the same interval by
        // itself.
        link.pause(SETTLE_BEFORE_FIRMWARE_MILLIS);
        pendingCrc = 123; // the display does not check this for firmware
        forced = true;
        send(firmware, OEPLProtocol.DATATYPE_FIRMWARE, R.string.updating_firmware);
    }

    /**
     * What became of a firmware transfer.
     * <p>
     * A success is the end of it. A failure is not: a display carried out of range mid transfer
     * is the ordinary case, the display keeps what it had, and the firmware picks the transfer
     * up where it stopped the next time round - so the note stays until the attempts are used
     * up. Either way this is kept out of the picture tallies.
     */
    private void noteFirmwareOutcome(final boolean success, final String reason) {
        if (success) {
            OEPLFirmware.done(address);
            OEPLStatusStore.recordCommand(address, "firmware written");
            LOG.info("{} is running the new firmware", address);
            return;
        }
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        if (OEPLFirmware.exhausted(prefs)) {
            OEPLFirmware.done(address);
            OEPLStatusStore.recordCommand(address,
                    "firmware gave up after " + OEPLFirmware.MAX_TRIES + " tries: " + reason);
        } else {
            OEPLStatusStore.recordCommand(address, "firmware " + reason
                    + ", try " + OEPLFirmware.tries(prefs) + " of " + OEPLFirmware.MAX_TRIES);
        }
    }

    /**
     * Puts the display's own card back after a firmware update.
     * <p>
     * A tag that has just been written to shows whatever the new firmware put on its panel,
     * which is not the card it is meant to show, and nothing but a new transfer will change
     * that. Two things are needed for it: the cached checksum has to go, because it still
     * describes a picture the panel no longer has, and the schedule has to come back in a minute
     * rather than at the end of the interval.
     */
    private void drawAgainAfterFirmware() {
        App.getDeviceSpecificSharedPrefs(address).edit()
                .putLong(OEPLPrefs.LAST_IMAGE_CRC, 0L).apply();
        LOG.info("{} has the new firmware, putting its card back in {} s", address,
                FIRMWARE_SETTLE_MILLIS / 1000);
        UpdateScheduler.requestRestore(context, address, FIRMWARE_SETTLE_MILLIS);
    }

    // ------------------------------------------------------------------ configuration

    private void handleConfiguration(final byte[] value) {
        config = OEPLDisplayConfig.parse(value);
        LOG.info("display reports {}", config);
        OEPLEventLog.note(address, OEPLEventLog.PANEL,
                "settings say ", config.bufferWidth, "x", config.bufferHeight, ", ",
                config.colorCount(), " colours, type 0x",
                Integer.toHexString(config.hardwareType));
        OEPLStatusStore.recordConfig(address, config);
        if (!config.valid) {
            LOG.error("could not make sense of the display configuration, raw {}",
                    Strings.bytesToHex(value));
            final OEPLDisplayConfig fallback = catalogueConfig();
            if (fallback != null) {
                LOG.info("falling back to what the catalogue says about 0x{}",
                        Integer.toHexString(fallback.hardwareType));
                config = fallback;
            }
        }

        // None of the bookkeeping below may stop the picture from being sent, so each piece is
        // isolated: an exception here used to leave the display stuck half initialized.
        try {
            OEPLPrefs.storePanel(address, config);
        } catch (final Exception e) {
            LOG.error("could not store the panel configuration", e);
        }
        try {
            UpdateScheduler.reschedule(context, display);
        } catch (final Exception e) {
            LOG.error("could not schedule the periodic refresh", e);
        }
        try {
            final int millivolts = App.getDeviceSpecificSharedPrefs(address)
                    .getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
            if (millivolts > 0) {
                reportBattery(millivolts);
            }
        } catch (final Exception e) {
            LOG.error("could not report the battery level", e);
        }

        // Some firmwares answer the hardware read with the settings structure as well, so this
        // may be the only answer the user's "read configuration" button ever gets.
        if (configReadRequested && config.valid) {
            configReadRequested = false;
            announceConfig(config);
        }

        // the hardware read follows right behind and is more accurate, so let that one decide
        pushUpdateIfNeeded(config.fromDynamicRead ? SETTLE_MILLIS : HARDWARE_READ_MILLIS);
    }

    /**
     * The display describing its own hardware. This overrides whatever the stored settings blob
     * claimed, because it is what the firmware actually drives the panel with.
     */
    private void handleDynamicConfiguration(final byte[] value) {
        final OEPLDisplayConfig dynamic = OEPLDisplayConfig.parseDynamic(value);
        if (!dynamic.valid) {
            LOG.warn("dynamic hardware read came back unusable: {}", Strings.bytesToHex(value));
            if (configReadRequested) {
                configReadRequested = false;
                Notify.toast(context.getString(R.string.oepl_weather_config_read_failed),
                        5000, Notify.WARN);
            }
            return;
        }
        LOG.info("dynamic hardware read: {}", dynamic);
        OEPLEventLog.note(address, OEPLEventLog.PANEL,
                "hardware says ", dynamic.bufferWidth, "x", dynamic.bufferHeight, ", ",
                dynamic.colorCount(), " colours, type 0x",
                Integer.toHexString(dynamic.hardwareType));
        OEPLStatusStore.recordConfig(address, dynamic);
        final boolean changed = config == null
                || config.bufferWidth != dynamic.bufferWidth
                || config.bufferHeight != dynamic.bufferHeight
                || config.colors != dynamic.colors
                || config.hardwareType != dynamic.hardwareType;
        if (config != null) {
            // the hardware read says nothing about these, so keep what the settings blob gave us
            dynamic.bleAdvertisingInterval = config.bleAdvertisingInterval;
            dynamic.oeplEnabled = config.oeplEnabled;
            dynamic.settingsVersion = config.settingsVersion;
        }
        config = dynamic;

        try {
            OEPLPrefs.storePanel(address, config);
        } catch (final Exception e) {
            LOG.error("could not store the panel configuration", e);
        }

        if (configReadRequested) {
            configReadRequested = false;
            announceConfig(config);
        }
        if (changed) {
            // geometry or palette moved, so whatever the panel shows no longer matches our cache
            App.getDeviceSpecificSharedPrefs(address).edit()
                    .putLong(OEPLPrefs.LAST_IMAGE_CRC, 0L).apply();
            forced = true;
            pushUpdateIfNeeded();
        }
    }

    private void announceConfig(final OEPLDisplayConfig panel) {
        final OEPLTagTypes.TagType type = panel.tagType();
        Notify.toast(context.getString(R.string.oepl_weather_config_read,
                        type != null ? type.name : OEPLTagTypes.nameOf(panel.hardwareType),
                        panel.bufferWidth, panel.bufferHeight, panel.colors),
                5000, Notify.INFO);
    }

    /**
     * The fallback for a display that did not describe itself: what it is was in its
     * advertisement, and what panel sits behind that hardware type is in the catalogue.
     */
    private synchronized void drawFromCatalogueIfSilent() {
        if (config != null && config.valid) {
            return;
        }
        if (!isReady()) {
            return;
        }
        final OEPLDisplayConfig fallback = catalogueConfig();
        if (fallback == null) {
            LOG.warn("the display described neither itself nor its hardware type, "
                    + "so there is nothing to draw against");
            return;
        }
        LOG.info("no usable configuration came from the display, drawing from the catalogue: {}",
                fallback);
        config = fallback;
        OEPLStatusStore.recordConfig(address, fallback);
        pushUpdateIfNeeded();
    }

    /** The panel behind the hardware type the tag advertised, or null when that is unknown. */
    @Nullable
    private OEPLDisplayConfig catalogueConfig() {
        final int hardwareType = App.getDeviceSpecificSharedPrefs(address)
                .getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        if (hardwareType < 0) {
            return null;
        }
        final OEPLDisplayConfig fallback = OEPLDisplayConfig.fromCatalogue(hardwareType);
        return fallback.valid ? fallback : null;
    }

    /**
     * What the display says about itself: the firmware it is running, when that was built, and
     * what it is measuring right now. This is where the firmware version in the overview comes
     * from - the advertisement carries it too, but only a phone that happens to be listening
     * ever reads one.
     */
    private void handleSystemInfo(final byte[] value) {
        final OEPLProtocol.SystemInfo info = OEPLProtocol.systemInfo(value);
        if (info == null) {
            return;
        }
        LOG.info("{} runs firmware {} ({}), up for {} s, {} mV", address, info.firmwareVersion,
                info.built.isEmpty() ? "no build stamp" : info.built,
                info.uptimeMillis / 1000, info.batteryMillivolts);
        OEPLEventLog.note(address, OEPLEventLog.PANEL, "firmware ", info.firmwareVersion,
                info.built.isEmpty() ? "" : ", built " + info.built,
                ", up for ", info.uptimeMillis / 60000, " min");
        OEPLStatusStore.recordSystemInfo(address, info);
        if (info.batteryMillivolts > 1000 && info.batteryMillivolts < 5000) {
            reportBattery(info.batteryMillivolts);
        }
    }

    /**
     * What the display says is on its panel.
     * <p>
     * The phone skips a transfer whose picture is byte for byte the one it last got through -
     * which is right as long as the panel is still showing it. A display that restarts is not:
     * it comes up drawing a screen of its own, and from then on the identifier it reports is zero
     * rather than the dataVer of our picture.
     */
    private void handleShownImage(final byte[] value) {
        final OEPLProtocol.ShownImage shown = OEPLProtocol.shownImage(value);
        if (shown == null) {
            return;
        }
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final long ours = prefs.getLong(OEPLPrefs.LAST_IMAGE_CRC, 0L);
        final boolean mine = shown.is(ours);
        LOG.info("{} shows {}, which is {} we last sent it", address,
                shown.isOwnScreen() ? "a screen of its own"
                        : "image " + Long.toHexString(shown.dataVersion)
                        + " from slot " + shown.slot,
                mine ? "what" : "not what");
        OEPLEventLog.note(address, OEPLEventLog.SHOWS, shown.isOwnScreen()
                ? "a screen of its own" + (ours == 0L ? "" : ", so our card goes out again")
                : "image " + Long.toHexString(shown.dataVersion) + " from slot " + shown.slot
                + (mine ? ", which is ours" : ", which is not ours"));
        OEPLStatusStore.recordShownImage(address, shown, mine);
        if (ours == 0L || mine) {
            return;     // nothing of ours on it yet, or ours is what it shows
        }
        prefs.edit().putLong(OEPLPrefs.LAST_IMAGE_CRC, 0L)
                .putInt(OEPLStatusStore.SHOWN_IMAGE_REACTED, shown.crc)
                .apply();
        forced = true;  // the note it would have been skipped against is gone, and so is the skip
        pushUpdateIfNeeded();
    }

    /** Live battery voltage and panel temperature, far more current than the advertisement. */
    private void handleDebugInfo(final byte[] value) {
        if (value.length < 8) {
            return;
        }
        final int millivolts = ((value[2] & 0xff) << 8) | (value[3] & 0xff);
        final int panelTemperature = value[7]; // signed celsius, as read from the panel itself
        LOG.info("display reports {} mV, panel {} C", millivolts, panelTemperature);
        if (millivolts > 1000 && millivolts < 5000) {
            OEPLPrefs.storeAdvertisement(address, millivolts, panelTemperature);
            reportBattery(millivolts);
        }
    }

    /**
     * The display has answered something, so it was there - and that is worth writing down
     * wherever the picture ended up. Once per connection, because this is a file write and a
     * firmware transfer answers a thousand times.
     */
    private synchronized void noteContact() {
        if (contactNoted) {
            return;
        }
        contactNoted = true;
        OEPLStatusStore.recordConnect(address);
    }

    public void reportBattery(final int millivolts) {
        display.setBattery(OEPLPrefs.batteryPercent(millivolts), millivolts / 1000f);
        display.sendDeviceUpdateIntent(context);
    }

    // ------------------------------------------------------------------ the update itself

    private void pushUpdateIfNeeded() {
        pushUpdateIfNeeded(SETTLE_MILLIS);
    }

    /**
     * Renders the current card and pushes it, unless the result is byte for byte what the panel
     * is already showing - in which case the radio goes quiet again immediately. Several replies
     * land in quick succession while connecting and each of them could ask for a picture, so they
     * are coalesced: a second transfer would overwrite the buffers of the first one mid flight
     * and wedge the connection.
     */
    private synchronized void pushUpdateIfNeeded(final long settleMillis) {
        if (stopped) {
            return;
        }
        if (goingToSleep || commandSession) {
            // this connection was opened for a command, and a picture behind it would be a
            // transfer into a display that is rebooting, sleeping or about to be let go
            LOG.info("{} is busy with a command, not sending a picture", address);
            return;
        }
        if (config == null || !config.valid) {
            LOG.warn("no usable panel configuration, nothing to send");
            disconnectIfTransient();
            return;
        }
        if (pendingPush != null) {
            pendingPush.cancel(false);
        }
        try {
            pendingPush = worker.schedule(this::renderAndSend, settleMillis,
                    TimeUnit.MILLISECONDS);
        } catch (final Exception e) {
            LOG.debug("the render thread is already gone", e);
        }
    }

    private void renderAndSend() {
        if (payload != null) {
            LOG.debug("a transfer is already running, not starting another one");
            return;
        }
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        // One panel for the whole picture. Everything from here on - the size it is drawn at, the
        // turn it is given, the palette, the row length it is packed to and the size the display
        // is told - comes from this one snapshot, so that a configuration reply landing halfway
        // through cannot leave the picture packed one way and announced another.
        final OEPLDisplayConfig panel = config;
        if (panel == null || !panel.valid) {
            LOG.warn("no usable panel configuration by the time the picture was to be drawn");
            disconnectIfTransient();
            return;
        }

        final String waitingFor = CardContentFactory.waitingForSource(prefs);
        if (waitingFor != null) {
            LOG.info("{} for {}, leaving the panel as it is", waitingFor, address);
            OEPLStatusStore.recordWaiting(address, waitingFor);
            cancelWatchdog();
            disconnectIfTransient();
            return;
        }

        // The last word on freshness, and the only one every push goes through. The scheduler
        // normally has the forecast in hand before the radio even comes up, so this returns
        // immediately; it matters for the pushes that come from somewhere else entirely.
        final boolean fresh = OEPLContentSync.freshen(prefs, OEPLContentSync.RENDER_BUDGET_MILLIS,
                address);
        final long weatherAt = OpenMeteoClient.cachedAtMillis();
        OEPLStatusStore.recordWeatherAge(address,
                weatherAt > 0 ? System.currentTimeMillis() - weatherAt : -1);
        if (!fresh && OEPLPrefs.useOpenMeteo(prefs)) {
            // drawn from what was at hand; come back shortly rather than in a whole interval
            LOG.info("content could not be refreshed in time, scheduling a follow-up");
            UpdateScheduler.requestFollowUp(context, address, 3 * 60_000L);
        }

        final Bitmap card = renderCard(prefs, panel);
        final byte[] encoded = encode(card, prefs, panel);
        final long crc = crc32(encoded);

        // Kept so the app can show what the display was last asked to show - and flattened to
        // the panel's own colours first, which is the difference between what the panel shows
        // and what the renderer drew. Everything on a card is drawn with smoothed edges; the
        // encoder quantises a copy of the pixels and the bitmap itself kept its greys, so the
        // app has been showing a softer, cleaner picture than any of these panels can make.
        // The access point path has always flattened it; this one had not.
        CardMaker.flatten(card, prefs, panel);
        OEPLStatusStore.storePreview(context, address, card, rotation(prefs, panel));
        OEPLEventLog.note(address, OEPLEventLog.DRAW, OEPLPrefs.contentType(prefs), " at ",
                card.getWidth(), "x", card.getHeight(), ", ", kilobytes(encoded.length),
                " packed", forced ? ", asked for whatever it looks like" : "");

        if (!forced && crc == prefs.getLong(OEPLPrefs.LAST_IMAGE_CRC, 0L)) {
            LOG.info("rendered card is unchanged, skipping the transfer entirely");
            OEPLEventLog.note(address, OEPLEventLog.SAME,
                    "byte for byte what the panel already has, nothing sent");
            OEPLStatusStore.recordUnchanged(address);
            cancelWatchdog();
            UpdateScheduler.noteSuccess(context, address);
            disconnectIfTransient();
            return;
        }
        if (!samePanel(panel, config)) {
            // The display described itself while this picture was being drawn, and the panel it
            // describes is not the one the picture was packed for. Sending it anyway is the
            // sideways picture; the reply that moved the configuration has asked for a picture
            // of its own, which will be drawn against the panel as it now stands.
            LOG.info("the panel moved from {}x{} while drawing, dropping this picture",
                    panel.bufferWidth, panel.bufferHeight);
            OEPLEventLog.note(address, OEPLEventLog.FAIL, "the panel was described again while "
                    + "this card was being drawn, so it is drawn once more");
            return;
        }
        pendingCrc = crc;
        transferIsFirmware = false;
        transferStarted = System.currentTimeMillis();
        transferRawBytes = panel.planeSizeBytes() * panel.planeCount();
        send(encoded, OEPLProtocol.DATATYPE_ZLIB, R.string.sending_image);
    }

    /** Whether a picture packed for one reading of the panel still belongs on another. */
    private static boolean samePanel(final OEPLDisplayConfig a, final OEPLDisplayConfig b) {
        return a != null && b != null && a.bufferWidth == b.bufferWidth
                && a.bufferHeight == b.bufferHeight && a.colorCount() == b.colorCount();
    }

    /**
     * Rotation to apply, taking the OpenEPaperLink catalogue as the default. The panel is handed
     * in rather than read from the field, so that the turn a picture is given is the one that
     * belongs to the geometry it was drawn at.
     */
    private int rotation(final SharedPreferences prefs, @Nullable final OEPLDisplayConfig panel) {
        return CardMaker.rotation(prefs, panel);
    }

    /** Whether to draw accents in yellow, likewise defaulting to the catalogue. */
    private boolean accentIsYellow(final SharedPreferences prefs,
                                   @Nullable final OEPLDisplayConfig panel) {
        return CardMaker.accentIsYellow(prefs, panel);
    }

    private Bitmap renderCard(final SharedPreferences prefs, final OEPLDisplayConfig panel) {
        return CardMaker.render(context, display, prefs, panel);
    }

    /** Tells the user which source is missing instead of just leaving the card blank. */
    private String emptyHint(final SharedPreferences prefs) {
        return CardMaker.emptyHint(context, prefs);
    }

    private byte[] encode(final Bitmap bitmap, final SharedPreferences prefs,
                          final OEPLDisplayConfig panel) {
        final boolean yellow = accentIsYellow(prefs, panel);
        final int[] pixels = OEPLImageCodec.pixelsOf(bitmap);
        final int[] palette = OEPLImageCodec.palette(panel.colorCount(), yellow);
        OEPLImageCodec.quantize(pixels, palette);
        // The row length is the bitmap's own, not the panel's. The renderer promises a bitmap of
        // exactly the buffer it was given, so the two are the same thing - but they are the same
        // thing only as long as nobody packs one picture to another picture's width, and that is
        // precisely what reaches the panel as a sideways smear.
        final int width = bitmap.getWidth();
        final int height = bitmap.getHeight();
        final byte[] planes = OEPLImageCodec.packPlanes(pixels, width, height,
                panel.colorCount(), yellow, OEPLPrefs.invertImage(prefs), false);
        return OEPLImageCodec.compressedPayload(planes, width, height, panel.planeCount());
    }

    // ------------------------------------------------------------------ the transfer

    private synchronized void send(final byte[] data, final int dataType,
                                   final int progressText) {
        payload = data;
        currentBlock = -1;
        currentChunk = -1;
        blockCount = (payload.length + OEPLProtocol.BLOCK_SIZE - 1) / OEPLProtocol.BLOCK_SIZE;
        LOG.info("sending {} bytes as {} block(s), type 0x{}", payload.length, blockCount,
                Integer.toHexString(dataType));
        display.setBusyTask(context.getString(progressText));
        display.sendDeviceUpdateIntent(context);
        progressShown = true;
        TransferNotice.show(context, display.getAliasOrName(),
                context.getString(progressText), 0);
        link.write(OEPLProtocol.availableData(pendingCrc, payload.length, dataType));
    }

    private synchronized void startBlock(final byte[] value) {
        if (payload == null || value.length < 12) {
            return;
        }
        armWatchdog(); // progress, so the clock starts over - a firmware image takes minutes
        currentBlock = value[11] & 0xff;
        currentChunk = 0;
        blockData = OEPLProtocol.encodeBlock(payload, currentBlock);
        if (blockData == null) {
            LOG.error("tag asked for block {} which is past the end of the payload", currentBlock);
            finishTransfer(false, false, "asked for block " + currentBlock + " of " + blockCount);
            return;
        }
        // a short connection interval for the duration of the transfer; we disconnect right after
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_CONNECTION_FAST));
        link.write(OEPLProtocol.encodeChunk(blockData, currentBlock, currentChunk));
        if (blockCount > 0) {
            TransferNotice.show(context, display.getAliasOrName(),
                    context.getString(transferIsFirmware
                            ? R.string.updating_firmware : R.string.sending_image),
                    (int) (100f * currentBlock / blockCount));
        }
    }

    private synchronized void sendChunk(final boolean advance) {
        if (blockData == null) {
            return;
        }
        if (advance) {
            currentChunk++;
        }
        link.write(OEPLProtocol.encodeChunk(blockData, currentBlock, currentChunk));
    }

    private void finishTransfer(final boolean success, final boolean alreadyShown) {
        finishTransfer(success, alreadyShown, "failed");
    }

    /**
     * Ends the transfer, and says why when it did not work. The reason is what the info screen
     * shows afterwards - "failed" on its own leaves nothing to do but try again and hope, which
     * is exactly the position a transfer that works every other time puts somebody in.
     */
    private synchronized void finishTransfer(final boolean success, final boolean alreadyShown,
                                             final String reason) {
        if (alreadyShown) {
            LOG.info("the tag already shows this picture");
            OEPLEventLog.note(address, OEPLEventLog.SAME,
                    "the display says it already shows this one");
            OEPLStatusStore.recordUnchanged(address);
        }
        if (success && !alreadyShown && !transferIsFirmware) {
            final long took = transferStarted > 0
                    ? System.currentTimeMillis() - transferStarted : 0;
            App.getDeviceSpecificSharedPrefs(address).edit()
                    .putLong(OEPLPrefs.LAST_IMAGE_CRC, pendingCrc)
                    .putLong(OEPLPrefs.LAST_UPDATE_MILLIS, System.currentTimeMillis())
                    // what the display should be broadcasting from now on, so that the next thing
                    // it broadcasts instead of this is a change and gets reacted to
                    .putInt(OEPLStatusStore.SHOWN_IMAGE_REACTED,
                            OEPLProtocol.imageCrc(pendingCrc))
                    .putLong(OEPLStatusStore.SHOWN_IMAGE_VERSION, pendingCrc & 0xffffffffL)
                    .putBoolean(OEPLStatusStore.SHOWN_IMAGE_IS_OURS, true)
                    .apply();
            final SharedPreferences settings = App.getDeviceSpecificSharedPrefs(address);
            OEPLStatusStore.recordTransfer(address, transferRawBytes,
                    payload != null ? payload.length : 0, true, took,
                    OEPLPrefs.contentType(settings));
            OEPLEventLog.note(address, OEPLEventLog.SENT,
                    kilobytes(payload != null ? payload.length : 0), " of ",
                    kilobytes(transferRawBytes), " raw, in ", took / 1000, ".",
                    (took % 1000) / 100, " s");
        } else if (!success) {
            OEPLEventLog.note(address, OEPLEventLog.FAIL,
                    transferIsFirmware ? "firmware: " : "", reason == null ? "?" : reason);
            OEPLStatusStore.recordFailure(address, reason);
        }
        if (transferIsFirmware) {
            noteFirmwareOutcome(success, reason);
        }
        cancelWatchdog();
        clearProgress();
        if (success) {
            UpdateScheduler.noteSuccess(context, address);
        } else {
            UpdateScheduler.noteFailure(context, address);
        }
        if (transferIsFirmware && success) {
            drawAgainAfterFirmware();
        }
        payload = null;
        blockData = null;
        blockCount = -1;
        currentBlock = -1;
        currentChunk = -1;
        forced = false;

        display.unsetBusyTask();
        display.sendDeviceUpdateIntent(context);
        disconnectIfTransient();
    }

    /**
     * Starts the clock on this connection. A tag that answers the handshake and then stops
     * talking - a weak link, a flat cell, a firmware that lost its place mid transfer - would
     * otherwise hold the link open until Android eventually tore it down, with the schedule still
     * believing an update was in progress.
     */
    private synchronized void armWatchdog() {
        cancelWatchdog();
        try {
            watchdog = worker.schedule(this::giveUp, WATCHDOG_MILLIS, TimeUnit.MILLISECONDS);
        } catch (final Exception e) {
            LOG.debug("could not arm the watchdog", e);
        }
    }

    private void giveUp() {
        LOG.warn("the display stopped answering, giving this connection up");
        clearProgress();
        // where it stopped, which is the difference between a tag that never took the picture and
        // one that broke off halfway through it
        final String where = blockCount < 0 ? "no answer"
                : String.format(Locale.ROOT, "no answer at block %d/%d part %d",
                currentBlock + 1, blockCount, currentChunk);
        OEPLStatusStore.recordFailure(address, where);
        OEPLEventLog.note(address, OEPLEventLog.FAIL, where);
        if (transferIsFirmware) {
            // on the record even though nothing ever came back, which is how a firmware that
            // hangs rather than fails gets used up and eventually let go of
            noteFirmwareOutcome(false, where);
        }
        synchronized (this) {
            payload = null;
            blockData = null;
            blockCount = -1;
            currentBlock = -1;
            currentChunk = -1;
        }
        display.unsetBusyTask();
        display.sendDeviceUpdateIntent(context);
        UpdateScheduler.noteFailure(context, address);
        link.close();
    }

    private synchronized void cancelWatchdog() {
        if (watchdog != null) {
            watchdog.cancel(false);
            watchdog = null;
        }
    }

    /**
     * Takes the "sending picture" notification out of the status bar. It is an ongoing
     * notification, so it stays there until somebody removes it - and nothing else does. Every
     * way out of a transfer passes through here.
     */
    private void clearProgress() {
        if (!progressShown) {
            return;
        }
        progressShown = false;
        TransferNotice.clear(context);
    }

    /** Drops the link unless the user asked to stay connected, for example while experimenting. */
    private void disconnectIfTransient() {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        if (OEPLPrefs.stayConnected(prefs)) {
            return;
        }
        LOG.info("work done, dropping the connection to save the tag battery");
        link.close();
    }

    // ------------------------------------------------------------------ what the user asks for

    /** Sets the tag's own clock, which it wants as local time with the bytes lowest first. */
    public void setTime() {
        final byte[] arg = OEPLProtocol.unixTimeArgument(System.currentTimeMillis(),
                TimeZone.getDefault());
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_SET_UNIXTIME, arg));
        link.pause(100);
        // Setting the time also puts the tag into its clock mode, where it draws a clock of its
        // own over the panel every minute - which on a display whose whole purpose is the picture
        // we push is vandalism. So the clock screen is switched off again in the same breath; the
        // time itself stays set.
        link.write(OEPLProtocol.command(OEPLProtocol.CMD_DISABLE_UNIXTIME));
    }

    /** Writes one of the three settings that are the display's own. */
    public void sendHardwareSetting(final String key) {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        switch (key) {
            case OEPLPrefs.PREF_MODEL: {
                final int type = OEPLPrefs.model(prefs);
                if (type < 0) {
                    return; // automatic, nothing to push to the display
                }
                link.write(OEPLProtocol.command(OEPLProtocol.CMD_SET_TYPE,
                        (byte) ((type >> 8) & 0xff), (byte) (type & 0xff)));
                break;
            }
            case OEPLPrefs.PREF_ADV_INTERVAL: {
                int interval = 3200;
                try {
                    interval = Integer.parseInt(
                            prefs.getString(OEPLPrefs.PREF_ADV_INTERVAL, "3200"));
                } catch (final Exception ignored) {
                    // the stored value is not a number, so the default stands
                }
                link.write(OEPLProtocol.command(OEPLProtocol.CMD_BLE_PERIOD,
                        (byte) ((interval >> 8) & 0xff), (byte) (interval & 0xff)));
                break;
            }
            case OEPLPrefs.PREF_OEPL_PROTOCOL: {
                final boolean enable = prefs.getBoolean(OEPLPrefs.PREF_OEPL_PROTOCOL, false);
                link.write(OEPLProtocol.command(enable
                        ? OEPLProtocol.CMD_OEPL_ENABLE : OEPLProtocol.CMD_OEPL_DISABLE));
                break;
            }
            default:
                break;
        }
    }

    /** Lets the user push an arbitrary picture or a firmware image over this link. */
    private void install(final Uri uri) {
        try {
            final de.atc1441.oepllink.core.UriHelper file =
                    de.atc1441.oepllink.core.UriHelper.get(uri, context);
            if (file.getFileName().toLowerCase(Locale.ROOT).endsWith(".bin")) {
                try (InputStream in = new BufferedInputStream(file.openInputStream())) {
                    final byte[] firmware = Files.readAll(in, 262144);
                    if (!OEPLProtocol.looksLikeFirmware(firmware)) {
                        LOG.error("that .bin does not look like firmware for this display");
                        Notify.toast(context.getString(
                                R.string.oepl_tools_firmware_not_firmware), 5000, Notify.ERROR);
                        return;
                    }
                    // Noted on the display before a single block goes out. A firmware transfer
                    // that breaks off is the ordinary case rather than the exceptional one, and
                    // the note is what picks it up again instead of losing it.
                    OEPLFirmware.arm(context, address, uri, firmware);
                    commandSession = true;
                    commandSessionOver = true;
                    startArmedFirmware();
                }
                return;
            }
            final OEPLDisplayConfig panel = config;
            if (panel == null || !panel.valid) {
                LOG.error("panel geometry unknown, cannot scale the picture");
                return;
            }
            // Read down towards the panel rather than at full resolution. A picture out of a
            // phone's own camera is a hundred times the pixels of the largest tag there is,
            // and decoding one whole is an OutOfMemoryError - which is an Error, not an
            // exception, so the catch at the foot of this method never saw it and the app
            // simply vanished.
            final Bitmap source = OEPLImageSource.read(context, uri,
                    panel.bufferWidth, panel.bufferHeight);
            if (source == null) {
                LOG.error("could not read the picture to send");
                Notify.toast(context.getString(R.string.oepl_image_unreadable), 4000,
                        Notify.ERROR);
                return;
            }
            final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
            final Bitmap fitted = letterbox(source, panel.bufferWidth, panel.bufferHeight,
                    rotation(prefs, panel));

            final boolean yellow = accentIsYellow(prefs, panel);
            final int[] pixels = OEPLImageCodec.pixelsOf(fitted);
            final int[] palette = OEPLImageCodec.palette(panel.colorCount(), yellow);
            // a photograph benefits from dithering, unlike the rendered card
            OEPLImageCodec.dither(pixels, palette, fitted.getWidth(), fitted.getHeight());
            final byte[] planes = OEPLImageCodec.packPlanes(pixels, fitted.getWidth(),
                    fitted.getHeight(), panel.colorCount(), yellow,
                    OEPLPrefs.invertImage(prefs), false);
            final byte[] encoded = OEPLImageCodec.compressedPayload(planes, fitted.getWidth(),
                    fitted.getHeight(), panel.planeCount());

            transferIsFirmware = false;
            forced = true;
            pendingCrc = crc32(encoded);
            transferStarted = System.currentTimeMillis();
            transferRawBytes = panel.planeSizeBytes() * panel.planeCount();
            send(encoded, OEPLProtocol.DATATYPE_ZLIB, R.string.sending_image);
        } catch (final Exception | OutOfMemoryError e) {
            LOG.error("could not read the file to install", e);
        }
    }

    private static Bitmap letterbox(final Bitmap source, final int width, final int height,
                                    final int rotation) {
        final boolean quarterTurn = rotation == 90 || rotation == 270;
        final int w = quarterTurn ? height : width;
        final int h = quarterTurn ? width : height;

        final Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.WHITE);

        final float scale = Math.min((float) w / source.getWidth(),
                (float) h / source.getHeight());
        final int dw = Math.round(source.getWidth() * scale);
        final int dh = Math.round(source.getHeight() * scale);
        final Rect dst = new Rect((w - dw) / 2, (h - dh) / 2,
                (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, null, dst, paint);

        if (rotation == 0) {
            return out;
        }
        final Matrix matrix = new Matrix();
        matrix.postRotate(rotation);
        return Bitmap.createBitmap(out, 0, 0, w, h, matrix, true);
    }

    /**
     * A setting changed, so the card is drawn again and offered to the tag.
     * <p>
     * The cached picture is marked stale first, otherwise the identical-image check would skip
     * the push - and the quiet hours and the shortest time between two pushes do not apply to
     * this one either. Both of those exist so that what the phone does by itself cannot thrash
     * the panel; this is a person who has just changed what the display shows and is waiting in
     * front of it.
     */
    public static void settingChanged(final Context context, final OeplDisplay display,
                                      final String key) {
        final String address = display.getAddress();
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final TagSession open = LinkManager.sessionOf(address);

        // The three that are a command rather than a value. Each of them wants the link, and a
        // display is asleep almost always - so when there is no link the request is left where
        // the next connection will find it: a configuration read is part of every handshake, a
        // pending action is drained at the start of one, and a firmware is a note on the display.
        if (OEPLPrefs.PREF_READ_CONFIG.equals(key)) {
            if (open != null && open.isReady()) {
                open.requestConfigurationRead();
            } else {
                UpdateScheduler.requestUpdateNow(context, display);
            }
            return;
        }
        if (OEPLPrefs.PREF_ACTION.equals(key) || OEPLPrefs.PREF_FIRMWARE_START.equals(key)) {
            if (open != null && open.isReady()) {
                open.carryOutNow(OEPLPrefs.PREF_FIRMWARE_START.equals(key));
            } else {
                UpdateScheduler.requestUpdateNow(context, display);
            }
            return;
        }

        if (OEPLPrefs.PREF_UPDATE_INTERVAL.equals(key)
                || OEPLPrefs.PREF_CATCH_UP.equals(key)
                || OEPLPrefs.PREF_QUIET.equals(key)
                || OEPLPrefs.PREF_QUIET_START.equals(key)
                || OEPLPrefs.PREF_QUIET_END.equals(key)
                || OEPLPrefs.PREF_OPPORTUNISTIC.equals(key)
                || OEPLPrefs.PREF_REQUIRE_ADVERTISEMENT.equals(key)) {
            // the interval decides how often the controller reports what it heard, so the
            // background listening has to be registered again with the new figure, and a changed
            // quiet window has to move the alarm that is already armed
            UpdateScheduler.reschedule(context, display);
            return;
        }
        if (LINK_KEYS.contains(key)) {
            return; // how the link is opened, which the next update reads for itself
        }

        final TagSession session = open;
        if (HARDWARE_KEYS.contains(key)) {
            if (session != null && session.isReady()) {
                session.sendHardwareSetting(key);
            }
            if (!OEPLPrefs.PREF_MODEL.equals(key)) {
                return;
            }
            // a different display type is a different panel, so what was drawn for the old one
            // no longer fits and has to be drawn again
        }

        prefs.edit().putLong(OEPLPrefs.LAST_IMAGE_CRC, 0L).apply();
        if (OEPLPrefs.PREF_WEATHER_SOURCE.equals(key)
                || OEPLPrefs.PREF_WEATHER_LOCATION.equals(key)) {
            OpenMeteoClient.invalidate();
        }
        if (OEPLPrefs.PREF_RSS_URL.equals(key)) {
            OeplRssClient.invalidate();
        }
        if (OEPLFirmware.worthTrying(prefs)) {
            // This display has been promised a firmware, which takes the whole link for minutes.
            // A picture pushed into that is at best refused and at worst breaks the transfer off
            // halfway - so the refresh is neither forced through nor dropped, it is put behind
            // the firmware. The picture is already marked stale a few lines up, which is what
            // makes it go out afterwards.
            LOG.info("{} is owed a firmware, the new card goes out behind it", address);
            UpdateScheduler.requestRestore(context, address, FIRMWARE_SETTLE_MILLIS);
            return;
        }
        if (session != null && session.isReady()) {
            session.forced = true;
            session.pushUpdateIfNeeded();
        } else {
            UpdateScheduler.requestUpdateNow(context, display);
        }
    }

    /** Settings the display itself has to be told about. */
    private static final java.util.Set<String> HARDWARE_KEYS = new java.util.HashSet<>(
            java.util.Arrays.asList(
                    OEPLPrefs.PREF_MODEL,
                    OEPLPrefs.PREF_ADV_INTERVAL,
                    OEPLPrefs.PREF_OEPL_PROTOCOL));

    /**
     * Settings about how the link is opened. They change neither the picture nor the schedule:
     * the next update reads them when it runs.
     */
    private static final java.util.Set<String> LINK_KEYS = new java.util.HashSet<>(
            java.util.Arrays.asList(
                    OEPLPrefs.PREF_STAY_CONNECTED,
                    OEPLPrefs.PREF_CONNECT_WINDOW,
                    OEPLPrefs.PREF_CONNECT_ATTEMPTS,
                    OEPLPrefs.PREF_LIVE_UPDATES,
                    OEPLPrefs.PREF_MIN_GAP));

    /**
     * Something arrived on the phone that a card may be showing. Pushes right away, but only
     * when the card actually shows what just changed - a display set to the calendar has no
     * reason to redraw because a chat message arrived.
     */
    public static void liveUpdate(final Context context, final String relevantContent) {
        for (final OeplDisplay display : de.atc1441.oepllink.core.Displays.all()) {
            try {
                final SharedPreferences prefs =
                        App.getDeviceSpecificSharedPrefs(display.getAddress());
                if (!OEPLPrefs.contentType(prefs).contains(relevantContent)) {
                    continue;
                }
                if (OEPLQuietHours.covers(prefs, System.currentTimeMillis())) {
                    // the quiet hours are kept here as well, because a display that is being
                    // held open would otherwise redraw all night on whatever arrives
                    continue;
                }
                final TagSession session = LinkManager.sessionOf(display.getAddress());
                if (session != null && session.isReady()) {
                    session.pushUpdateIfNeeded();
                } else {
                    UpdateScheduler.requestLiveUpdate(context, display);
                }
            } catch (final Exception e) {
                LOG.error("could not trigger a live update for {}", display.getAddress(), e);
            }
        }
    }

    /**
     * A size in the units a log is read in. A tenth of a kilobyte matters here: a drawn card is
     * often under one, and a line that says "0 kB of 10 kB" tells nobody anything.
     */
    private static String kilobytes(final int bytes) {
        if (bytes < 1024) {
            return String.format(Locale.ROOT, "%.1f kB", bytes / 1024f);
        }
        return (bytes / 1024) + " kB";
    }

    private static long crc32(final byte[] data) {
        final CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }
}
