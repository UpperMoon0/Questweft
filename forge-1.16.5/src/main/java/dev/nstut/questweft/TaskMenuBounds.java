package dev.nstut.questweft;

/** FTB widget coordinates are scaled GUI pixels. */
final class TaskMenuBounds {
    private TaskMenuBounds() {}

    static int height(int natural, int screen) {
        return Math.min(natural, Math.max(1, screen - 8));
    }

    static int start(int requested, int size, int screen) {
        int spare = Math.max(0, screen - size);
        int margin = Math.min(4, spare / 2);
        return Math.max(margin, Math.min(requested, spare - margin));
    }

    static int thumb(int visible, int content) {
        if (content <= visible) return visible;
        return Math.min(visible, Math.max(8, (int) ((long) visible * visible / content)));
    }

    static int offset(int visible, int content, int thumb, double scroll) {
        if (content <= visible) return 0;
        double fraction = Math.max(0, Math.min(1, scroll / (content - visible)));
        return (int) (fraction * (visible - thumb));
    }
}
