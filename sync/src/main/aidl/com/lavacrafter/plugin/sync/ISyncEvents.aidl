// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;
import com.lavacrafter.plugin.sync.SyncPeer;

/** sync1/0: peer changes, from the transport to the client that set this listener. */
oneway interface ISyncEvents {
    /** A peer appeared or any of its fields changed; carries its complete new state. */
    void onPeerChanged(in SyncPeer peer);
    /** The peer is no longer trusted and no longer listed by peers(). */
    void onPeerRemoved(String deviceId);
}
