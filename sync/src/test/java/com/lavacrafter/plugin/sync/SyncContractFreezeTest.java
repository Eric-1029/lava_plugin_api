// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;

import static org.junit.Assert.assertEquals;

import android.os.IBinder;
import android.os.Parcel;
import com.lavacrafter.plugin.api.ILavaPlugin;
import com.lavacrafter.plugin.api.PluginProtocol;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The released sync1/0 wire contract. The transport and client apps are built against different artifact
 * versions and talk through these names, transaction numbers, parameter lists and the SyncPeer layout, so
 * none of them may change; methods and SyncPeer fields are only appended, under a new capability minor.
 * Changing anything here is a protocol break and needs a new major (and an update of docs/PROTOCOL.md).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SyncContractFreezeTest {
    private static final int FIRST = IBinder.FIRST_CALL_TRANSACTION;

    @Test public void protocolNamesAndVersionsAreFixed() {
        assertEquals(3, PluginProtocol.MAJOR);
        assertEquals(0, PluginProtocol.MINOR);
        assertEquals("com.lavacrafter.sync", SyncProtocol.CAPABILITY);
        assertEquals(1, SyncProtocol.MAJOR);
        assertEquals(0, SyncProtocol.MINOR);
        assertEquals("com.lavacrafter.sync.TRANSPORT", SyncProtocol.ACTION_TRANSPORT);
        assertEquals("com.lavacrafter.sync.RECEIVER", SyncProtocol.ACTION_RECEIVER);
        assertEquals(".permission.SYNC", SyncProtocol.PERMISSION_SUFFIX);
        assertEquals(128, SyncProtocol.MAX_DEVICE_ID_CHARS);
    }

    @Test public void interfaceDescriptorsAreFixed() {
        assertEquals("com.lavacrafter.plugin.sync.ISyncTransport", ISyncTransport.DESCRIPTOR);
        assertEquals("com.lavacrafter.plugin.sync.ISyncEvents", ISyncEvents.DESCRIPTOR);
        assertEquals("com.lavacrafter.plugin.sync.ISyncReceiver", ISyncReceiver.DESCRIPTOR);
        assertEquals("com.lavacrafter.plugin.api.ILavaPlugin", ILavaPlugin.DESCRIPTOR);
    }

    /** Transaction numbers in call order; each method's capability minor is in docs/PROTOCOL.md. */
    @Test public void methodsKeepTheirTransactionNumbers() {
        assertEquals(FIRST, ISyncTransport.Stub.TRANSACTION_localDeviceId);
        assertEquals(FIRST + 1, ISyncTransport.Stub.TRANSACTION_peers);
        assertEquals(FIRST + 2, ISyncTransport.Stub.TRANSACTION_openChannel);
        assertEquals(FIRST + 3, ISyncTransport.Stub.TRANSACTION_setListener);
        assertEquals(FIRST, ISyncEvents.Stub.TRANSACTION_onPeerChanged);
        assertEquals(FIRST + 1, ISyncEvents.Stub.TRANSACTION_onPeerRemoved);
        assertEquals(FIRST, ISyncReceiver.Stub.TRANSACTION_onIncomingChannel);
    }

    @Test public void methodSignaturesAreFixed() {
        assertEquals(Arrays.asList(
            "String localDeviceId()",
            "ParcelFileDescriptor openChannel(String)",
            "SyncPeer[] peers()",
            "void setListener(ISyncEvents)"
        ), signatures(ISyncTransport.class));
        assertEquals(Arrays.asList(
            "void onPeerChanged(SyncPeer)",
            "void onPeerRemoved(String)"
        ), signatures(ISyncEvents.class));
        assertEquals(Arrays.asList("boolean onIncomingChannel(String,ParcelFileDescriptor)"), signatures(ISyncReceiver.class));
        assertEquals(Arrays.asList("IBinder getCapability(String,int,int)", "int negotiate(int,int)"), signatures(ILavaPlugin.class));
    }

    /** SyncPeer1: size, deviceId, name, online, allowed, ready; booleans as int 0/1. */
    @Test public void syncPeerLayoutIsFixed() {
        SyncPeer peer = new SyncPeer();
        peer.deviceId = "a1"; peer.name = "Tablet"; peer.online = true; peer.allowed = false; peer.ready = true;
        Parcel parcel = Parcel.obtain();
        try {
            peer.writeToParcel(parcel, 0);
            int end = parcel.dataPosition();
            parcel.setDataPosition(0);
            assertEquals(end, parcel.readInt());
            assertEquals("a1", parcel.readString());
            assertEquals("Tablet", parcel.readString());
            assertEquals(1, parcel.readInt());
            assertEquals(0, parcel.readInt());
            assertEquals(1, parcel.readInt());
            assertEquals(end, parcel.dataPosition());
        } finally { parcel.recycle(); }
    }

    private static List<String> signatures(Class<?> type) {
        List<String> out = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            StringBuilder s = new StringBuilder(method.getReturnType().getSimpleName()).append(' ')
                .append(method.getName()).append('(');
            Class<?>[] params = method.getParameterTypes();
            for (int i = 0; i < params.length; i++) s.append(i > 0 ? "," : "").append(params[i].getSimpleName());
            out.add(s.append(')').toString());
        }
        out.sort((a, b) -> a.substring(a.indexOf(' ') + 1).compareTo(b.substring(b.indexOf(' ') + 1)));
        return out;
    }
}
