// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.api;

interface ILavaPlugin {
    int negotiate(int major, int minor);
    IBinder getCapability(String capabilityId, int major, int minor);
}
