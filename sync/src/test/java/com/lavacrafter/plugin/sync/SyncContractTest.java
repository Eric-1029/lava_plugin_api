// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import com.lavacrafter.plugin.api.ILavaPlugin;
import com.lavacrafter.plugin.api.PluginProtocol;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Both roles of the sync capability through ILavaPlugin negotiation. Every call goes through Parcel
 * marshalling: {@link #remote} hides the local interface, so asInterface returns the generated proxy.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SyncContractTest {
    /** A Binder that forwards to {@code local} without exposing it, as a Binder from another process would. */
    private static IBinder remote(IBinder local) {
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                return local.transact(code, data, reply, flags);
            }
        };
    }

    /** Serves one role, as both apps do, under the base protocol and sync1/0. */
    private static final class Plugin extends ILavaPlugin.Stub {
        private final IBinder role;
        Plugin(IBinder role) { this.role = role; }
        @Override public int negotiate(int major, int minor) {
            return major == PluginProtocol.MAJOR && minor >= 0 ? PluginProtocol.MINOR : -1;
        }
        @Override public IBinder getCapability(String id, int major, int minor) {
            boolean compatible = SyncProtocol.CAPABILITY.equals(id) && major == SyncProtocol.MAJOR
                && minor >= 0 && minor <= SyncProtocol.MINOR;
            return compatible ? remote(role) : null;
        }
    }

    private static SyncPeer peer(String id, boolean online, boolean allowed, boolean ready) {
        SyncPeer peer = new SyncPeer();
        peer.deviceId = id; peer.name = "Device " + id; peer.online = online; peer.allowed = allowed; peer.ready = ready;
        return peer;
    }

    /** A transport with one ready peer and one offline peer; keeps the network end of each channel. */
    private static final class FakeTransport extends ISyncTransport.Stub {
        ISyncEvents listener;
        final List<ParcelFileDescriptor> networkEnds = new ArrayList<>();
        final List<ParcelFileDescriptor> handedEnds = new ArrayList<>();
        @Override public String localDeviceId() { return "self"; }
        @Override public SyncPeer[] peers() {
            return new SyncPeer[] {peer("ready", true, true, true), peer("offline", false, true, false)};
        }
        @Override public ParcelFileDescriptor openChannel(String peerId) {
            if (!"ready".equals(peerId)) return null;
            try {
                // A real transport hands out one end of a socket pair. Robolectric cannot pass sockets through a
                // Parcel, so this fake uses a pipe: the test only checks that the descriptor arrives intact.
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                handedEnds.add(pipe[0]);
                networkEnds.add(pipe[1]);
                return pipe[0];
            } catch (IOException error) {
                throw new IllegalStateException(error);
            }
        }
        @Override public void setListener(ISyncEvents listener) { this.listener = listener; }
    }

    private static final class RecordingEvents extends ISyncEvents.Stub {
        final List<String> events = new ArrayList<>();
        @Override public void onPeerChanged(SyncPeer peer) {
            events.add("changed " + peer.deviceId + " online=" + peer.online + " allowed=" + peer.allowed + " ready=" + peer.ready);
        }
        @Override public void onPeerRemoved(String deviceId) { events.add("removed " + deviceId); }
    }

    private static ISyncTransport bindTransport(FakeTransport transport) throws RemoteException {
        ILavaPlugin plugin = ILavaPlugin.Stub.asInterface(remote(new Plugin(transport)));
        assertEquals(PluginProtocol.MINOR, plugin.negotiate(PluginProtocol.MAJOR, PluginProtocol.MINOR));
        IBinder capability = plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR, SyncProtocol.MINOR);
        assertNotNull(capability);
        ISyncTransport proxy = ISyncTransport.Stub.asInterface(capability);
        assertFalse("calls must be marshalled", proxy instanceof FakeTransport);
        return proxy;
    }

    @Test public void incompatibleVersionsGrantNoBinder() throws RemoteException {
        ILavaPlugin plugin = ILavaPlugin.Stub.asInterface(remote(new Plugin(new FakeTransport())));
        assertNull(plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR + 1, 0));
        assertNull(plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR, SyncProtocol.MINOR + 1));
        assertNull(plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR, -1));
        assertNull(plugin.getCapability("com.lavacrafter.math", 2, 0));
        assertEquals(-1, plugin.negotiate(2, 0));
    }

    @Test public void clientReadsPeersAndReceivesEvents() throws RemoteException {
        FakeTransport transport = new FakeTransport();
        ISyncTransport proxy = bindTransport(transport);
        RecordingEvents events = new RecordingEvents();
        proxy.setListener(ISyncEvents.Stub.asInterface(remote(events)));
        assertEquals("self", proxy.localDeviceId());
        SyncPeer[] peers = proxy.peers();
        assertEquals(2, peers.length);
        assertEquals("ready", peers[0].deviceId);
        assertEquals("Device ready", peers[0].name);
        assertTrue(peers[0].online && peers[0].allowed && peers[0].ready);
        assertEquals("offline", peers[1].deviceId);
        assertFalse(peers[1].online || peers[1].ready);
        assertTrue(peers[1].allowed);

        assertNotNull(transport.listener);
        assertFalse("events must be marshalled", transport.listener instanceof RecordingEvents);
        transport.listener.onPeerChanged(peer("offline", true, true, true));
        transport.listener.onPeerRemoved("ready");
        assertEquals(List.of("changed offline online=true allowed=true ready=true", "removed ready"), events.events);

        proxy.setListener(null);
        assertNull(transport.listener);
    }

    @Test public void openChannelHandsOverTheDescriptor() throws Exception {
        FakeTransport transport = new FakeTransport();
        ISyncTransport proxy = bindTransport(transport);
        assertNull(proxy.openChannel("offline"));
        assertNull(proxy.openChannel("unknown"));
        try (ParcelFileDescriptor channel = proxy.openChannel("ready")) {
            assertNotNull(channel);
            assertEquals(1, transport.networkEnds.size());
            // Binder closes the transport's copy after writing the reply (PARCELABLE_WRITE_RETURN_VALUE);
            // Robolectric needs that done by hand before the received copy is usable.
            transport.handedEnds.get(0).close();
            try (ParcelFileDescriptor network = transport.networkEnds.get(0)) {
                send(network, "index");
                assertArrayEquals(bytes("index"), receive(channel, 5));
            }
        }
    }

    @Test public void receiverTakesOrRefusesIncomingChannels() throws Exception {
        List<String> received = new ArrayList<>();
        List<ParcelFileDescriptor> kept = new ArrayList<>();
        ISyncReceiver.Stub receiver = new ISyncReceiver.Stub() {
            @Override public boolean onIncomingChannel(String peerId, ParcelFileDescriptor channel) {
                received.add(peerId);
                if (!"ready".equals(peerId)) {
                    try { channel.close(); } catch (IOException ignored) { }
                    return false;
                }
                kept.add(channel);
                return true;
            }
        };
        ILavaPlugin plugin = ILavaPlugin.Stub.asInterface(remote(new Plugin(receiver)));
        assertNull(plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR, SyncProtocol.MINOR + 1));
        ISyncReceiver proxy = ISyncReceiver.Stub.asInterface(
            plugin.getCapability(SyncProtocol.CAPABILITY, SyncProtocol.MAJOR, SyncProtocol.MINOR));
        assertFalse("calls must be marshalled", proxy == receiver);

        ParcelFileDescriptor[] refused = ParcelFileDescriptor.createPipe();
        try (ParcelFileDescriptor handed = refused[0]; ParcelFileDescriptor network = refused[1]) {
            assertFalse(proxy.onIncomingChannel("stranger", handed));
        }
        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
        try (ParcelFileDescriptor network = pipe[1]) {
            // The transport closes its copy once the call returns.
            try (ParcelFileDescriptor handed = pipe[0]) {
                assertTrue(proxy.onIncomingChannel("ready", handed));
            }
            assertEquals(List.of("stranger", "ready"), received);
            try (ParcelFileDescriptor channel = kept.get(0)) {
                send(network, "data");
                assertArrayEquals(bytes("data"), receive(channel, 4));
            }
        }
    }

    /** The sync artifact works with the base artifact alone. */
    @Test public void needsNoMathClasses() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.lavacrafter.plugin.math.IMathPlugin"));
    }

    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }

    @SuppressWarnings("resource") // the streams share the descriptor, which the caller closes
    private static void send(ParcelFileDescriptor to, String text) throws IOException {
        OutputStream out = new FileOutputStream(to.getFileDescriptor());
        out.write(bytes(text));
        out.flush();
    }

    @SuppressWarnings("resource")
    private static byte[] receive(ParcelFileDescriptor from, int length) throws IOException {
        InputStream in = new FileInputStream(from.getFileDescriptor());
        byte[] out = new byte[length];
        int read = 0;
        while (read < length) {
            int n = in.read(out, read, length - read);
            if (n < 0) throw new IOException("closed after " + read + " bytes");
            read += n;
        }
        return out;
    }
}
