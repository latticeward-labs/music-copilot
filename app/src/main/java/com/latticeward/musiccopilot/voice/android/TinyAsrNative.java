// SPDX-License-Identifier: GPL-3.0-or-later
package com.latticeward.musiccopilot.voice.android;

/** JNI boundary for the pinned upstream TinyASR English probe runtime. */
final class TinyAsrNative {
    static { System.loadLibrary("tinyasrprobe"); }
    private TinyAsrNative() {}
    static native long load(byte[] asr, byte[] vad);
    static native long start(long model);
    static native byte[] push(long session, short[] samples, int count);
    static native byte[] finish(long session);
    static native void freeSession(long session);
    static native void freeModel(long model);
}
