// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Parcel;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SyncPeerTest {
    /** A newer transport may append fields; this reader skips them and the next value still reads. */
    @Test public void readerSkipsFieldsAppendedByANewerWriter() {
        Parcel parcel = Parcel.obtain();
        try {
            int start = parcel.dataPosition();
            parcel.writeInt(0);
            parcel.writeString("peer"); parcel.writeString("Phone");
            parcel.writeInt(1); parcel.writeInt(1); parcel.writeInt(1);
            parcel.writeLong(42L); parcel.writeString("a later field");
            int end = parcel.dataPosition();
            parcel.setDataPosition(start); parcel.writeInt(end - start); parcel.setDataPosition(end);
            parcel.writeString("next value");

            parcel.setDataPosition(0);
            SyncPeer peer = SyncPeer.CREATOR.createFromParcel(parcel);
            assertEquals("peer", peer.deviceId);
            assertEquals("Phone", peer.name);
            assertTrue(peer.online && peer.allowed && peer.ready);
            assertEquals("next value", parcel.readString());
        } finally { parcel.recycle(); }
    }

    /** An older writer sends fewer fields; the rest keep their defaults. */
    @Test public void missingTrailingFieldsKeepDefaults() {
        Parcel parcel = Parcel.obtain();
        try {
            int start = parcel.dataPosition();
            parcel.writeInt(0);
            parcel.writeString("peer");
            int end = parcel.dataPosition();
            parcel.setDataPosition(start); parcel.writeInt(end - start); parcel.setDataPosition(end);
            parcel.writeInt(7);

            parcel.setDataPosition(0);
            SyncPeer peer = SyncPeer.CREATOR.createFromParcel(parcel);
            assertEquals("peer", peer.deviceId);
            assertNull(peer.name);
            assertFalse(peer.online || peer.allowed || peer.ready);
            assertEquals(7, parcel.readInt());
        } finally { parcel.recycle(); }
    }

    @Test public void deviceIdsAreBoundedLowercaseFileNames() {
        assertTrue(SyncProtocol.isValidDeviceId("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));
        assertTrue(SyncProtocol.isValidDeviceId("a-z_0.9x"));
        assertTrue(SyncProtocol.isValidDeviceId("7"));
        assertTrue(SyncProtocol.isValidDeviceId("x".repeat(SyncProtocol.MAX_DEVICE_ID_CHARS)));
        assertFalse(SyncProtocol.isValidDeviceId(null));
        assertFalse(SyncProtocol.isValidDeviceId(""));
        assertFalse(SyncProtocol.isValidDeviceId("x".repeat(SyncProtocol.MAX_DEVICE_ID_CHARS + 1)));
        for (String bad : new String[] {"a b", "a/b", "..\\", "é", "a\u0000", "a\n", ".", "..", ".x", "-x", "_x", "a:b", "a.", "x..", "A", "Phone1", "CON"}) {
            assertFalse(bad, SyncProtocol.isValidDeviceId(bad));
        }
    }

    @Test public void permissionIsNamedAfterTheClient() {
        assertEquals("com.example.notes.debug.permission.SYNC", SyncProtocol.permission("com.example.notes.debug"));
    }
}
