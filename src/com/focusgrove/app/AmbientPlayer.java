package com.focusgrove.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * Stereo playback shell around AmbientSynth (v20 sound redo).
 * Sounds layer with fades, balanced gains and a soft limiter in the
 * synth; the user controls one master volume. No files/network.
 */
final class AmbientPlayer {
    static final String[] NAMES = {"Rain", "Forest", "Cafe", "Waves",
            "Fireplace", "Brown Noise"};
    private final AmbientSynth synth =
            new AmbientSynth(System.nanoTime() ^ 0x5DEECE66DL);
    private AudioTrack track;
    private Thread thread;
    private volatile boolean running = false;

    boolean isOn(int k) { return synth.isOn(k); }
    boolean anyOn() { return synth.anyOn(); }
    int current() {
        for (int i = 0; i < 6; i++) if (synth.isOn(i)) return i;
        return -1;
    }
    float volume() { return synth.volume(); }
    /** Bitmask of sounds currently on, for persistence. */
    int mask() {
        int m = 0;
        for (int i = 0; i < 6; i++) if (synth.isOn(i)) m |= (1 << i);
        return m;
    }
    /** Restore a saved selection after process death and resume. */
    synchronized void restore(int mask) {
        for (int i = 0; i < 6; i++) synth.setOn(i, (mask & (1 << i)) != 0);
        if (synth.anyOn()) startLocked();
    }
    void setVolume(float v) { synth.setVolume(v); }

    synchronized int toggle(int k) {
        synth.setOn(k, !synth.isOn(k));
        if (synth.anyOn()) startLocked();
        return synth.isOn(k) ? k : -1;
    }

    /** Stop everything instantly; the render loop exits once silent. */
    synchronized void stop() {
        for (int i = 0; i < 6; i++) synth.setOn(i, false);
    }

    private void startLocked() {
        if (running) return;
        running = true;
        thread = new Thread(this::loop, "ambient");
        thread.setDaemon(true);
        thread.start();
    }

    private void loop() {
        int rate = AmbientSynth.RATE;
        int minBuf = AudioTrack.getMinBufferSize(rate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t;
        try {
            t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf, 8192)) // small buffer: Stop is heard at once
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
        } catch (Exception e) {
            synchronized (this) { running = false; thread = null; }
            return;
        }
        track = t;
        t.play();
        float[] mix = new float[1024 * 2];
        short[] buf = new short[1024 * 2];
        while (!Thread.currentThread().isInterrupted()) {
            synth.render(mix, 1024);
            for (int i = 0; i < buf.length; i++) {
                float v = mix[i];
                if (v > 1f) v = 1f; else if (v < -1f) v = -1f;
                buf[i] = (short) (v * 32767f);
            }
            if (t.write(buf, 0, buf.length) < 0) break;
            if (synth.isSilent()) {
                // Everything faded out. Re-check under lock so a
                // toggle racing this exit is not lost.
                synchronized (this) {
                    if (synth.isSilent()) {
                        running = false;
                        thread = null;
                        break;
                    }
                }
            }
        }
        try { t.stop(); t.release(); } catch (Exception ignored) { }
        if (track == t) track = null;
        synchronized (this) {
            if (thread == Thread.currentThread()) {
                running = false;
                thread = null;
            }
            // A toggle may have arrived while we were shutting down.
            if (synth.anyOn()) startLocked();
        }
    }
}
