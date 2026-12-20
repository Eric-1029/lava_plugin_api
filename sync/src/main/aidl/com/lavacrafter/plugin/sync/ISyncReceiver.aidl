// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;
import android.os.ParcelFileDescriptor;

/** sync1/0: served by the sync client app (Lava Note); the transport binds it when a peer opens a channel. */
interface ISyncReceiver {
    /**
     * Hands over a channel the peer opened. The receiver owns its copy of the descriptor either way. Only true
     * keeps the channel, and the receiver closes its copy when done. Anything else refuses it: false, an
     * exception, or the receiver dying during the call; on every path that does not return true the receiver
     * closes its copy at once and the transport closes the stream. Returns at once; no sync work on this thread.
     * The transport keeps this service bound until it has closed its own end of the channel.
     */
    boolean onIncomingChannel(String peerId, in ParcelFileDescriptor channel);
}
