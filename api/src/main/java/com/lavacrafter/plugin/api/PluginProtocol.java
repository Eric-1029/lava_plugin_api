package com.lavacrafter.plugin.api;

public final class PluginProtocol {
    public static final int MAJOR = 1;
    public static final int MINOR = 0;
    public static final String HOST_PACKAGE = "com.lavacrafter.notes.debug";
    public static final String PLUGIN_PACKAGE = "com.lavacrafter.math.plugin.debug";
    public static final String SERVICE = "com.lavacrafter.math.plugin.MathPluginService";
    public static final String PERMISSION = "com.lavacrafter.notes.debug.permission.BIND_MATH_PLUGIN_POC";
    public static final int MAX_DOCUMENT_BYTES = 4096;
    public static final int MAX_SAMPLES = 2048;
    private PluginProtocol() {}
}
