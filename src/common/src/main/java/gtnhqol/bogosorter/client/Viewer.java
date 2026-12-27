package gtnhqol.bogosorter.client;

/** The recipe viewer (JEI's API, which NEI Rewrite serves too), filled in by the JEI plugin when one is installed. */
public interface Viewer {

    /** True while the viewer's search box has the keyboard. */
    boolean typing();
}
