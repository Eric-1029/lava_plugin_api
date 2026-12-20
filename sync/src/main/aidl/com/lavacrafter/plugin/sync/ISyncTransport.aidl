// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;
import android.os.ParcelFileDescriptor;
import com.lavacrafter.plugin.sync.ISyncEvents;
import com.lavacrafter.plugin.sync.SyncPeer;

/** sync1/0: served by the transport app (Lava Connect). Every call is short and returns at once. */
interface ISyncTransport {
    /** This device's ID in the same namespace as SyncPeer.deviceId. */
    String localDeviceId();
    /** Every trusted device, offline ones included. */
    SyncPeer[] peers();
    /**
     * Returns one end of a new stream socket pair connected to the peer, or null when the peer is unknown,
     * not ready, or the transport has no free channel. A stream that fails to open later closes the other end.
     */
    ParcelFileDescriptor openChannel(String peerId);
    /** Replaces this caller's listener; null removes it. Set it before reading peers() to miss no change. */
    void setListener(ISyncEvents listener);
}
