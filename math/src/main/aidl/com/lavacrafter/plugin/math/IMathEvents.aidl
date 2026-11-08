package com.lavacrafter.plugin.math;
import android.os.ParcelFileDescriptor;

oneway interface IMathEvents {
    void onOpened(String sessionId, long revision, int pluginPid, String engineVersion, in ParcelFileDescriptor editorDraft);
    void onEvaluated(String sessionId, long generation, in ParcelFileDescriptor samples, String error);
    void onSaveResult(String sessionId, String transactionId, long committedRevision, String error);
    void onError(String sessionId, String code, String message);
}
