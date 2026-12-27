package gtnhqol.bogosorter.sort;

import java.util.Locale;

/** The move and throw shortcuts, in the order GTNH checks them (ClientEventHandler.handleInput). */
public enum ShortcutKind {
    MOVE_ALL, MOVE_ALL_SAME, MOVE_SINGLE, MOVE_SINGLE_EMPTY, THROW_ALL, THROW_ALL_SAME;

    /** GTNH's name in keybinds.json and the language keys. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Throws also need the drop key. */
    public boolean throwing() {
        return this == THROW_ALL || this == THROW_ALL_SAME;
    }
}
