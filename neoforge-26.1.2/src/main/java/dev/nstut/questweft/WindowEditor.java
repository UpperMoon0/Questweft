package dev.nstut.questweft;

/** One editor session. FTB may replay every field on Save, including unchanged values. */
final class WindowEditor {
    int window, sustain;
    boolean consecutive;
    private final int originalSustain;

    WindowEditor(int window, int sustain, boolean consecutive) {
        this.window = window;
        this.originalSustain = this.sustain = sustain;
        this.consecutive = consecutive;
    }

    // A newly entered duration beats a replayed checkbox, including when both were enabled.
    // Checking fixed intervals wins when the old duration was left unedited.
    boolean fixed() {
        return consecutive && (sustain <= 0 || sustain == originalSustain);
    }

    int duration() {
        return fixed() ? 0 : sustain;
    }

    int width() {
        if (window <= 0 && (fixed() || sustain > 0)) return 1200;
        return fixed() ? Math.min(window, Window.LIMIT / 2) : window;
    }
}
