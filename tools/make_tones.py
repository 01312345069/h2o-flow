import math, os, struct, wave

RATE = 11025  # The highest note is 1.7 kHz, so more would only make the app bigger.
OUT = os.path.join(os.path.dirname(__file__), "../app/src/main/res/raw")
TONES = {
    "drop_1": [(0.0, 520), (0.45, 700), (0.95, 600)],
    "drop_2": [(0.0, 440), (0.60, 560)],
    "drop_3": [(0.0, 620), (0.30, 740), (0.60, 880), (1.10, 660)],
}
os.makedirs(OUT, exist_ok=True)
for name, drops in TONES.items():
    buf = [0.0] * (int(drops[-1][0] * RATE) + int(RATE * 0.9))
    for start, base in drops:
        phase = 0.0
        for i in range(int(RATE * 0.9)):
            t = i / RATE
            phase += 2 * math.pi * base * (1 + 0.9 * min(t / 0.07, 1)) / RATE
            amp = min(t / 0.004, 1) * math.exp(-6 * t) * 0.5
            buf[int(start * RATE) + i] += amp * math.sin(phase)
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(b"".join(
            struct.pack("<h", int(max(-1, min(1, s)) * 32000)) for s in buf))
