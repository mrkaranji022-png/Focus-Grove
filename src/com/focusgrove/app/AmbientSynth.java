package com.focusgrove.app;

/**
 * Procedural ambient sound synthesis (v23 realism pass). Pure Java, no
 * Android imports, so it can be rendered and measured off-device.
 *
 * v23 goals (user: sounds should feel real, natural and relaxing):
 *  - Softer highs everywhere: lower filter cutoffs per sound plus a
 *    gentle master one-pole roll-off, so nothing hisses or feels harsh
 *    on phone speakers / earbuds.
 *  - Natural, non-periodic variation: slow random-walk "wander" LFOs
 *    (instead of audible sine cycles) drive rain intensity, forest
 *    gusts, cafe murmur, wave period and fire breathing.
 *  - Realistic small details, kept quiet:
 *      Rain      - roof/body rumble under shaped pink noise, leaf
 *                  plinks (pitch-dropping droplets), soft patter, and
 *                  very rare, very soft distant thunder.
 *      Forest    - gusting wind through leaves, occasional rustles,
 *                  gentle distant birds (longer, lower, quieter notes,
 *                  long gaps - not chirpy).
 *      Cafe      - warm, dark, unintelligible murmur from two formant
 *                  bands with independent syllable wander, room tone,
 *                  rare soft cup clink.
 *      Waves     - slow swell with a wandering 11-15 s period, foam
 *                  hiss after the crest, deep undertow; level never
 *                  pumps to silence.
 *      Fireplace - warm rumble, soft hiss, clustered crackle pops
 *                  through a lowpass (no harsh snaps), occasional
 *                  bigger pop with a tiny low thump.
 *      Brown     - deep, smooth, extra-integrated brown noise with a
 *                  barely-there slow level drift.
 *  - Each sound fades in/out over ~1.4 s (no clicks, calmer entry).
 *  - Mix gain compensates for layered sounds (1/sqrt(n)) and a soft
 *    limiter keeps peaks below clipping even with all six on at full
 *    volume. DC blocker on the master bus.
 * No files, no network: everything is generated on the phone.
 */
final class AmbientSynth {
    static final int RATE = 44100;
    static final int SOUNDS = 6;
    // Rain, Forest, Cafe, Waves, Fireplace, Brown Noise.
    // Tuned by off-device renders so solo loudness feels matched.
    private static final float[] GAINS = {1.00f, 1.30f, 0.72f, 0.88f, 1.70f, 1.38f};

    private final boolean[] target = new boolean[SOUNDS];
    private final float[] level = new float[SOUNDS];
    private volatile float masterVolume = 0.6f;
    private long sample = 0;

    AmbientSynth(long seed) {
        for (int k = 0; k < SOUNDS; k++)
            for (int ch = 0; ch < 2; ch++)
                voices[k][ch] = new Voice(seed + k * 7919L + ch * 104729L, k, ch);
        rngState = seed ^ 0x9E3779B97F4A7C15L;
        if (rngState == 0) rngState = 0x2545F4914F6CDD1DL;
        nextBirdAt = RATE * 3;
        nextClinkAt = RATE * 12;
        // First thunder far away in time, if rain stays on that long.
        nextThunderAt = (long) (RATE * (45 + rnd() * 60));
        thunderFilter.lowpass(110, 0.6);
    }

    void setOn(int k, boolean on) {
        target[k] = on;
        // Turning a sound OFF is instant (Stop all / toggle off):
        // no fade-out delay. Fade-in stays gentle.
        if (!on) {
            level[k] = 0f;
            if (!anyOn()) { // Stop all: exact silence, no filter tail
                dcX[0] = dcX[1] = dcY[0] = dcY[1] = 0;
                lpY[0] = lpY[1] = 0;
                birdNotesLeft = birdNoteLeft = birdGapLeft = 0;
                clinkEnv = 0; thunderLeft = 0;
            }
        }
    }
    boolean isOn(int k) { return target[k]; }
    boolean anyOn() { for (boolean b : target) if (b) return true; return false; }
    boolean isSilent() {
        for (int k = 0; k < SOUNDS; k++)
            if (target[k] || level[k] > 0.001f) return false;
        return true;
    }
    void setVolume(float v) { masterVolume = Math.max(0f, Math.min(1f, v)); }
    float volume() { return masterVolume; }

    // ---- deterministic RNG (xorshift64*) ----
    private long rngState;
    private double rnd() { // [0,1)
        long x = rngState;
        x ^= x >>> 12; x ^= x << 25; x ^= x >>> 27;
        rngState = x;
        return ((x * 0x2545F4914F6CDD1DL) >>> 11) * (1.0 / 9007199254740992.0);
    }

    // ---- biquad (RBJ cookbook) ----
    private static final class Biquad {
        private double b0, b1, b2, a1, a2, x1, x2, y1, y2;
        void lowpass(double f, double q) { set(f, q, 0); }
        void highpass(double f, double q) { set(f, q, 1); }
        void bandpass(double f, double q) { set(f, q, 2); }
        private void set(double f, double q, int type) {
            double w = 2 * Math.PI * Math.min(f, RATE * 0.45) / RATE;
            double alpha = Math.sin(w) / (2 * q);
            double cos = Math.cos(w);
            double a0;
            if (type == 0) {          // lowpass
                b0 = (1 - cos) / 2; b1 = 1 - cos; b2 = (1 - cos) / 2;
                a0 = 1 + alpha; a1 = -2 * cos; a2 = 1 - alpha;
            } else if (type == 1) {   // highpass
                b0 = (1 + cos) / 2; b1 = -(1 + cos); b2 = (1 + cos) / 2;
                a0 = 1 + alpha; a1 = -2 * cos; a2 = 1 - alpha;
            } else {                  // bandpass, constant 0 dB peak gain
                b0 = alpha; b1 = 0; b2 = -alpha;
                a0 = 1 + alpha; a1 = -2 * cos; a2 = 1 - alpha;
            }
            b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0;
        }
        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return y;
        }
    }

    /** Per-sound, per-channel synthesis state. */
    private static final class Voice {
        long rng;
        final double[] pink = new double[7];
        double brown = 0, brown2 = 0;
        final Biquad f1 = new Biquad(), f2 = new Biquad(), f3 = new Biquad(),
                f4 = new Biquad(), f5 = new Biquad();
        // Slow random-walk wander LFOs in [-1, 1]: natural variation
        // without an audible repeating cycle.
        double slow = 0, slowTarget = 0, slow2 = 0, slow2Target = 0;
        double phase = 0; // waves swell phase (integrated, wandering period)
        // droplet / crackle / rustle burst state
        double burstEnv = 0, burstDecay = 0.99, burstPhase = 0, burstFreq = 1200;
        double env2 = 0, env2Decay = 0.99; // rustle / thump envelope
        final int sound, ch;
        Voice(long seed, int sound, int ch) {
            this.sound = sound; this.ch = ch;
            rng = seed == 0 ? 0x123456789L : seed;
            phase = ch * 0.22; // ears slightly out of step, like a real shore
            switch (sound) {
                case 0: // Rain: soft body + roof rumble + patter
                    f1.highpass(260, 0.7); f2.lowpass(5200, 0.6);
                    f3.bandpass(2300, 0.5); f4.lowpass(170, 0.7); break;
                case 1: // Forest: deep wind + canopy leaves + rustle
                    f1.lowpass(300, 0.7); f2.bandpass(2400, 0.45);
                    f3.bandpass(1300, 0.5); f4.bandpass(750, 0.5);
                    f5.lowpass(140, 0.7); break;
                case 2: // Cafe: two dark formant bands + room tone
                    f1.bandpass(420, 0.55); f2.bandpass(880, 0.55);
                    f3.lowpass(150, 0.7); f4.lowpass(640, 0.7);
                    f5.highpass(140, 0.7); break;
                case 3: // Waves (f1 cutoff swept while rendering)
                    f1.lowpass(600, 0.7); f2.bandpass(1500, 0.5);
                    f3.lowpass(130, 0.7); break;
                case 4: // Fireplace: rumble + warm hiss + soft crackle
                    f1.lowpass(200, 0.7); f2.bandpass(650, 0.5);
                    f3.lowpass(3200, 0.7); f4.bandpass(1100, 0.6); break;
                default: // Brown Noise: deep and smooth
                    f1.lowpass(620, 0.7); f2.highpass(24, 0.7); break;
            }
        }
        double white() {
            long x = rng;
            x ^= x >>> 12; x ^= x << 25; x ^= x >>> 27;
            rng = x;
            return (((x * 0x2545F4914F6CDD1DL) >>> 11)
                    * (1.0 / 9007199254740992.0)) * 2 - 1;
        }
        /** Paul Kellet pink noise, roughly -3 dB/octave. */
        double pinkNoise(double white) {
            pink[0] = 0.99886 * pink[0] + white * 0.0555179;
            pink[1] = 0.99332 * pink[1] + white * 0.0750759;
            pink[2] = 0.96900 * pink[2] + white * 0.1538520;
            pink[3] = 0.86650 * pink[3] + white * 0.3104856;
            pink[4] = 0.55000 * pink[4] + white * 0.5329522;
            pink[5] = -0.7616 * pink[5] - white * 0.0168980;
            double out = pink[0] + pink[1] + pink[2] + pink[3]
                    + pink[4] + pink[5] + pink[6] + white * 0.5362;
            pink[6] = white * 0.115926;
            return out * 0.11;
        }
        double brownNoise(double white) {
            brown = (brown + 0.02 * white) / 1.02;
            return brown * 3.5;
        }
        /** Extra-smooth brown: second leaky integrator stage. */
        double deepBrown(double white) {
            brown = (brown + 0.02 * white) / 1.02;
            brown2 += 0.012 * (brown * 3.5 - brown2);
            return brown2;
        }
    }

    private final Voice[][] voices = new Voice[SOUNDS][2];

    /**
     * Advance a voice's slow random-walk wander. retargetProb is per
     * sample; coeff sets how fast it drifts toward its target. Result
     * stays roughly in [-1, 1] and never repeats with a fixed period.
     */
    private double wander(Voice v, double retargetProb, double coeff) {
        if (rnd() < retargetProb) v.slowTarget = rnd() * 2 - 1;
        v.slow += coeff * (v.slowTarget - v.slow);
        return v.slow;
    }
    private double wander2(Voice v, double retargetProb, double coeff) {
        if (rnd() < retargetProb) v.slow2Target = rnd() * 2 - 1;
        v.slow2 += coeff * (v.slow2Target - v.slow2);
        return v.slow2;
    }

    // Bird phrase state (forest)
    private long nextBirdAt;
    private int birdNotesLeft = 0, birdNoteLeft = 0, birdNoteTotal = 1, birdGapLeft = 0;
    private double birdPhase = 0, birdFreq = 2800, birdFreqTarget = 2800,
            birdPan = 0, birdAmp = 0.02;
    // Cafe clink state
    private long nextClinkAt;
    private double clinkEnv = 0, clinkPhase = 0, clinkPan = 0, clinkBase = 2400;
    // Distant thunder state (rain only, very rare and soft)
    private long nextThunderAt;
    private int thunderLeft = 0, thunderTotal = 1;
    private double thunderPan = 0, thunderBrown = 0;
    private final Biquad thunderFilter = new Biquad();
    // Master DC blocker + gentle high-frequency roll-off
    private final double[] dcX = new double[2], dcY = new double[2];
    private final double[] lpY = new double[2];
    private double compSmooth = 1;

    /** Render interleaved stereo float samples in [-1, 1]. */
    void render(float[] out, int frames) {
        float fadeStep = 1f / (1.4f * RATE);
        // One-pole lowpass ~8.5 kHz: takes the edge off hiss/crackle.
        final double lpAlpha = 0.70;
        for (int i = 0; i < frames; i++, sample++) {
            double sumLevels = 0;
            for (int k = 0; k < SOUNDS; k++) {
                float t = target[k] ? 1f : 0f;
                if (level[k] < t) level[k] = Math.min(t, level[k] + fadeStep);
                else if (level[k] > t) level[k] = Math.max(t, level[k] - fadeStep);
                sumLevels += level[k];
            }
            double comp = 1.0 / Math.sqrt(Math.max(1.0, sumLevels));
            compSmooth += 0.001 * (comp - compSmooth);
            double master = Math.pow(masterVolume, 1.5) * 1.35 * compSmooth;

            double bird = birdSample();
            double clink = clinkSample();
            double thunder = thunderSample();
            for (int ch = 0; ch < 2; ch++) {
                double mix = 0;
                for (int k = 0; k < SOUNDS; k++) {
                    if (level[k] <= 0.0005f) continue;
                    mix += voiceSample(k, ch) * GAINS[k] * level[k];
                }
                if (level[1] > 0.0005f)
                    mix += bird * level[1] * (ch == 0 ? 1 - birdPan : 1 + birdPan) * 0.5;
                if (level[2] > 0.0005f)
                    mix += clink * level[2] * (ch == 0 ? 1 - clinkPan : 1 + clinkPan) * 0.5;
                if (level[0] > 0.0005f)
                    mix += thunder * level[0] * (ch == 0 ? 1 - thunderPan : 1 + thunderPan) * 0.5;
                double x = mix * master;
                // DC blocker, soft HF roll-off, then soft limiter
                // (transparent below 0.75, capped at 1.0: no clipping).
                double y = x - dcX[ch] + 0.995 * dcY[ch];
                dcX[ch] = x; dcY[ch] = y;
                lpY[ch] += lpAlpha * (y - lpY[ch]);
                y = lpY[ch];
                double a = Math.abs(y);
                if (a > 0.75)
                    y = Math.signum(y) * (0.75 + 0.25 * Math.tanh((a - 0.75) / 0.25));
                out[i * 2 + ch] = (float) y;
            }
        }
    }

    private double voiceSample(int k, int ch) {
        Voice v = voices[k][ch];
        double white = v.white();
        switch (k) {
            case 0: { // Rain: soft body + roof rumble + patter + leaf plinks
                double pink = v.pinkNoise(white);
                double body = v.f2.process(v.f1.process(pink));
                double roof = v.f4.process(v.brownNoise(white)) * 0.30;
                double patter = v.f3.process(white) * 0.10;
                // Intensity drifts slowly, like real rain easing and
                // strengthening over tens of seconds.
                double intensity = 0.90 + 0.10 * wander(v, 0.00004, 0.00004);
                double drop = 0;
                if (v.burstEnv > 0.001) {
                    // Leaf plink: pitch falls as the droplet lands.
                    v.burstFreq *= 0.99985;
                    v.burstPhase += 2 * Math.PI * v.burstFreq / RATE;
                    drop = Math.sin(v.burstPhase) * v.burstEnv * 0.030;
                    v.burstEnv *= v.burstDecay;
                } else if (rnd() < 0.00009) { // ~4 plinks/s/ear, quiet
                    v.burstEnv = 0.25 + rnd() * 0.55;
                    v.burstDecay = Math.exp(-1.0 / ((0.035 + rnd() * 0.055) * RATE));
                    v.burstFreq = 950 + rnd() * 750;
                    v.burstPhase = 0;
                }
                return (body * 1.45 + patter) * intensity + roof * intensity + drop;
            }
            case 1: { // Forest: layered wind through canopy (birds in mix)
                // Two independent slow gusts: deep air movement and
                // the leaf canopy answering a moment later, like a
                // real breeze travelling through trees.
                double g = wander(v, 0.00005, 0.00007);
                double g2 = wander2(v, 0.00007, 0.00011);
                double gust = 0.60 + 0.40 * g;
                double canopy = 0.45 + 0.55 * (0.5 + 0.5 * g2) * gust;
                double pink = v.pinkNoise(white);
                double deep = v.f5.process(v.deepBrown(white)) * 0.55 * gust;
                double wind = v.f1.process(pink) * 1.55 * gust;
                double midLeaves = v.f4.process(pink) * 0.55 * canopy;
                double topLeaves = v.f2.process(white) * 0.040 * canopy * canopy;
                double rustle = 0;
                if (v.env2 > 0.001) {
                    // Rustle swells then settles (attack via env curve)
                    rustle = v.f3.process(white) * v.env2 * 0.060;
                    v.env2 *= v.env2Decay;
                } else if (rnd() < 0.000010) { // a rustle every ~2.5 s/ear
                    v.env2 = 0.25 + rnd() * 0.65;
                    v.env2Decay = Math.exp(-1.0 / ((0.35 + rnd() * 0.7) * RATE));
                }
                return deep + wind + midLeaves + topLeaves
                        + rustle * (0.4 + 0.6 * canopy);
            }
            case 2: { // Cafe: warm unintelligible murmur + room tone
                double pink = v.pinkNoise(white);
                // Two formant bands wander independently, like many
                // distant voices merging; heavy lowpass keeps every
                // word unintelligible.
                double a1 = 0.75 + 0.25 * wander(v, 0.00025, 0.0009);
                double a2 = 0.75 + 0.25 * wander2(v, 0.00020, 0.0007);
                double murmur = v.f4.process(v.f5.process(
                        v.f1.process(pink) * a1 + v.f2.process(pink) * 0.7 * a2)) * 2.6;
                double room = v.f3.process(v.deepBrown(white)) * 0.45;
                return murmur + room;
            }
            case 3: { // Waves: slow swell, wandering period, foam, undertow
                double w = wander(v, 0.000025, 0.000025);
                double period = 16.0 + 3.0 * w; // 13-19 s slow ocean swell
                v.phase += 2 * Math.PI / (period * RATE);
                double s1 = 0.5 + 0.5 * Math.sin(v.phase);
                // Long calm trough, slow rise, soft crest.
                double swell = Math.pow(s1, 1.8);
                double second = Math.pow(0.5 + 0.5
                        * Math.sin(v.phase * 0.5 + 1.2), 2.0);
                if ((sample & 63) == 0)
                    v.f1.lowpass(260 + 620 * swell, 0.7);
                double body = v.f1.process(v.pinkNoise(white)) * 1.9;
                // Foam arrives after the crest and lingers, very soft.
                double foamPhase = Math.pow(
                        0.5 + 0.5 * Math.sin(v.phase - 1.05), 3.5);
                double foam = v.f2.process(white) * 0.045 * foamPhase;
                double undertow = v.f3.process(v.deepBrown(white))
                        * 0.42 * (1.05 - swell);
                // Floor stays up: deep calm, never pumps to silence.
                return body * (0.40 + 0.52 * swell + 0.14 * second)
                        + foam + undertow;
            }
            case 4: { // Fireplace: warm rumble + hiss + clustered soft pops
                double rumble = v.f1.process(v.deepBrown(white)) * 1.0;
                double hiss = v.f2.process(v.pinkNoise(white)) * 0.14;
                double crackle = 0;
                if (v.burstEnv > 0.001) {
                    // Through a lowpass: a warm pop, not a harsh snap.
                    crackle = v.f3.process(v.f4.process(white)) * v.burstEnv * 1.1;
                    v.burstEnv *= v.burstDecay;
                } else if (rnd() < 0.00013) { // ~6 pops/s/ear, clustered
                    double r = rnd();
                    v.burstEnv = 0.10 + r * r * r * 0.9; // mostly tiny
                    v.burstDecay = Math.exp(-1.0 / ((0.005 + rnd() * 0.020) * RATE));
                    if (r > 0.92) { // occasional bigger pop: add a low thump
                        v.env2 = 0.5 + rnd() * 0.5;
                        v.env2Decay = Math.exp(-1.0 / (0.09 * RATE));
                        v.burstPhase = 0;
                        v.burstFreq = 75 + rnd() * 40;
                    }
                }
                double thump = 0;
                if (v.env2 > 0.001) {
                    v.burstPhase += 2 * Math.PI * v.burstFreq / RATE;
                    thump = Math.sin(v.burstPhase) * v.env2 * 0.05;
                    v.env2 *= v.env2Decay;
                }
                double breathe = 0.93 + 0.07 * wander(v, 0.00008, 0.00012);
                return (rumble + hiss) * breathe + crackle + thump;
            }
            default: { // Brown Noise: deep, smooth, barely drifting
                double drift = 0.97 + 0.03 * wander(v, 0.00002, 0.00002);
                return v.f2.process(v.f1.process(v.deepBrown(white))) * 1.15 * drift;
            }
        }
    }

    /**
     * Occasional gentle bird phrase: 1-3 long, low, quiet notes with
     * smooth glides and long gaps. Distant, not chirpy.
     */
    private double birdSample() {
        if (level[1] <= 0.0005f) return 0;
        if (birdNotesLeft == 0 && birdNoteLeft == 0 && birdGapLeft == 0) {
            if (sample < nextBirdAt) return 0;
            birdNotesLeft = 1 + (int) (rnd() * 3);
            birdPan = rnd() * 1.2 - 0.6;
            birdAmp = 0.010 + rnd() * 0.011; // distant, gentle
            nextBirdAt = sample + (long) (RATE * (7 + rnd() * 11));
        }
        if (birdGapLeft > 0) { birdGapLeft--; return 0; }
        if (birdNoteLeft == 0) {
            if (birdNotesLeft == 0) return 0;
            birdNotesLeft--;
            birdNoteTotal = (int) (RATE * (0.22 + rnd() * 0.20));
            birdNoteLeft = birdNoteTotal;
            birdFreq = 2100 + rnd() * 800;
            // Glide gently toward a nearby pitch, up or down.
            birdFreqTarget = birdFreq * (0.92 + rnd() * 0.16);
            birdPhase = 0;
        }
        birdNoteLeft--;
        double u = 1 - (double) birdNoteLeft / birdNoteTotal;
        // Pitch arcs up then settles, with a soft vibrato: a real
        // songbird note, not a sine beep.
        double arc = Math.sin(Math.PI * u);
        double freq = birdFreq + (birdFreqTarget - birdFreq) * u
                + arc * 140 + Math.sin(u * 40) * 18 * arc;
        birdPhase += 2 * Math.PI * freq / RATE;
        double env = Math.sin(Math.PI * u);
        env = Math.max(0, Math.min(1, env));
        if (birdNoteLeft == 0) birdGapLeft = (int) (RATE * (0.16 + rnd() * 0.22));
        // Fundamental + breathy harmonic + faint forest echo.
        return (Math.sin(birdPhase) + 0.12 * Math.sin(2 * birdPhase + 0.6)
                + 0.05 * Math.sin(birdPhase * 0.5))
                * env * env * birdAmp;
    }

    /** Rare, very soft cup clink in the cafe. */
    private double clinkSample() {
        if (level[2] <= 0.0005f) return 0;
        if (clinkEnv <= 0.001) {
            if (sample < nextClinkAt) return 0;
            clinkEnv = 0.4 + rnd() * 0.5;
            clinkPhase = 0;
            clinkPan = rnd() * 1.4 - 0.7;
            clinkBase = 2100 + rnd() * 700;
            nextClinkAt = sample + (long) (RATE * (14 + rnd() * 20));
        }
        clinkPhase += 2 * Math.PI / RATE;
        double s = Math.sin(clinkPhase * clinkBase) * 0.6
                + Math.sin(clinkPhase * clinkBase * 1.48) * 0.25
                + Math.sin(clinkPhase * clinkBase * 2.1) * 0.08;
        double out = s * clinkEnv * 0.018;
        clinkEnv *= Math.exp(-1.0 / (0.30 * RATE));
        return out;
    }

    /**
     * Very rare, very soft distant thunder under the rain: a slow
     * low rumble swell over a few seconds, never a crack. Only while
     * Rain is on; first one at least ~45 s in.
     */
    private double thunderSample() {
        if (level[0] <= 0.0005f) {
            thunderLeft = 0;
            if (sample >= nextThunderAt)
                nextThunderAt = sample + (long) (RATE * (45 + rnd() * 60));
            return 0;
        }
        if (thunderLeft == 0) {
            if (sample < nextThunderAt) return 0;
            thunderTotal = (int) (RATE * (2.5 + rnd() * 2.0));
            thunderLeft = thunderTotal;
            thunderPan = rnd() * 0.8 - 0.4;
            nextThunderAt = sample + (long) (RATE * (60 + rnd() * 90));
        }
        thunderLeft--;
        double progress = 1 - (double) thunderLeft / thunderTotal;
        double env = Math.sin(Math.PI * progress);
        env = env * env; // slow attack, slow release
        double white = rnd() * 2 - 1;
        thunderBrown = (thunderBrown + 0.02 * white) / 1.02;
        return thunderFilter.process(thunderBrown * 3.5) * env * 0.35;
    }
}
