package org.black_ixx.playerpoints.dialogs;

/**
 * Checks whether the server exposes Paper's dialog API without loading any
 * Paper-only classes on servers that do not have it.
 */
public final class PaperDialogSupport {

    private static final boolean AVAILABLE;

    static {
        boolean available;
        try {
            Class.forName("io.papermc.paper.dialog.Dialog");
            Class<?> dialogLike = Class.forName("net.kyori.adventure.dialog.DialogLike");
            Class<?> audience = Class.forName("net.kyori.adventure.audience.Audience");
            audience.getMethod("showDialog", dialogLike);
            audience.getMethod("closeDialog");
            available = true;
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            available = false;
        }
        AVAILABLE = available;
    }

    private PaperDialogSupport() {
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

}
