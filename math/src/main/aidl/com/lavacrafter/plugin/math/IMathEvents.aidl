// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

oneway interface IMathEvents {
    void onOpened(String sessionId, int pluginPid, String engineVersion);
    void onEvaluated(String sessionId, long generation, String error);
    void onError(String sessionId, String code, String message);
    void onExactEvaluated(String sessionId, long generation, String error);
}
