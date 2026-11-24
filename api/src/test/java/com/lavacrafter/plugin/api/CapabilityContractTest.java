// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.api;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CapabilityContractTest {
    private static final class EchoPlugin extends ILavaPlugin.Stub {
        private final Binder echo = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                if (code != FIRST_CALL_TRANSACTION) return false;
                reply.writeString(data.readString());
                return true;
            }
        };
        @Override public int negotiate(int major, int minor) {
            return major == PluginProtocol.MAJOR && minor >= 0 ? PluginProtocol.MINOR : -1;
        }
        @Override public IBinder getCapability(String id, int major, int minor) {
            return "example.echo".equals(id) && major == 1 && minor == 0 ? echo : null;
        }
    }

    @Test public void nonMathCapabilityWorksWithBaseArtifactAlone() throws Exception {
        EchoPlugin plugin = new EchoPlugin();
        assertEquals(0, plugin.negotiate(PluginProtocol.MAJOR, 0));
        IBinder capability = plugin.getCapability("example.echo", 1, 0);
        assertNotNull(capability);
        Parcel input = Parcel.obtain(), output = Parcel.obtain();
        try {
            input.writeString("hello"); input.setDataPosition(0);
            assertTrue(capability.transact(IBinder.FIRST_CALL_TRANSACTION, input, output, 0));
            output.setDataPosition(0); assertEquals("hello", output.readString());
        } finally { input.recycle(); output.recycle(); }
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.lavacrafter.plugin.math.IMathPlugin"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.lavacrafter.plugin.api.document.DocumentEnvelope"));
    }

    @Test public void incompatibleBaseOrCapabilityDoesNotGrantBinder() {
        EchoPlugin plugin = new EchoPlugin();
        assertEquals(-1, plugin.negotiate(99, 0));
        assertEquals(-1, plugin.negotiate(1, 0));
        assertEquals(-1, plugin.negotiate(2, 0));
        assertEquals(0, plugin.negotiate(PluginProtocol.MAJOR, 0));
        assertNull(plugin.getCapability("unknown", 1, 0));
        assertNull(plugin.getCapability("example.echo", 2, 0));
        assertNull(plugin.getCapability("example.echo", 1, -1));
        assertNull(plugin.getCapability("example.echo", 1, 1));
        assertEquals(-1, plugin.negotiate(99, 0));
        assertNotNull(plugin.getCapability("example.echo", 1, 0));
    }
}
