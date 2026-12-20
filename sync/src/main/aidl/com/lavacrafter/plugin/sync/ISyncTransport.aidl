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
    /**
     * Replaces this caller's listener; null removes it. Events arrive on Binder threads and can overtake the
     * reply to peers(), so a client sets its listener first, holds back the events that arrive until it has
     * applied the result of peers(), and then applies them in order.
     */
    void setListener(ISyncEvents listener);
}
