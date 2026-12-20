// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;

/**
 * sync1/0: one device the transport trusts. Written with a leading size, so readers skip fields they do
 * not know and keep defaults for fields an older writer did not send; fields are only ever appended.
 */
parcelable SyncPeer {
    /** The transport's device ID (see SyncProtocol.isValidDeviceId); stable while the device stays trusted. */
    String deviceId;
    /** Name the user gave the device, for display only. */
    String name;
    /** Connected to this device now. */
    boolean online;
    /** The user allows sync with this device on this device. */
    boolean allowed;
    /** A channel can be opened now: online, allowed on both devices, and the peer accepts sync channels. */
    boolean ready;
}
