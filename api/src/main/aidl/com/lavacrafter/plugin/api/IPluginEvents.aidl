package com.lavacrafter.plugin.api;

import android.os.ParcelFileDescriptor;

oneway interface IPluginEvents {
    void onOpened(String sessionId, long revision, int pluginPid, String engineVersion);
    void onEvaluated(String sessionId, long generation, in ParcelFileDescriptor samples, String error);
    void onSaveResult(String sessionId, long requestId, long revision, String error);
    void onError(String sessionId, String code, String message);
}
