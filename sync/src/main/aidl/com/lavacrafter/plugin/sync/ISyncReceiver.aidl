// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;
import android.os.ParcelFileDescriptor;

/** sync1/0: served by the sync client app (Lava Note); the transport binds it when a peer opens a channel. */
interface ISyncReceiver {
    /**
     * Hands over a channel the peer opened. The receiver owns its copy of the descriptor either way. Returns
     * true when it keeps the channel (and closes it when done), false when it refuses it (it closes its copy at
     * once and the transport closes the stream). Returns at once; no sync work on this thread.
     */
    boolean onIncomingChannel(String peerId, in ParcelFileDescriptor channel);
}
