package com.regta3.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Locates each title's game folder and validates it. The folder is the
 * user's own installation, read in place with full storage access; nothing
 * is copied. Saves travel with each game in its userfiles directory.
 */
public final class GameFolders {
    public static final String PREFS = "launcher";
    private static final String KEY_PATH = "game_path_";

    public static final class Validation {
        public final boolean valid;
        public final String message;
        public final List<String> missing;

        Validation(boolean valid, String message, List<String> missing) {
            this.valid = valid;
            this.message = message;
            this.missing = missing;
        }
    }

    private GameFolders() {
    }

    public static File configDir(Context context, Title title) {
        File dir = new File(context.getFilesDir(), "titles/" + title.id);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("Cannot create config directory " + dir);
        }
        return dir;
    }

    public static String gamePath(Context context, Title title) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PATH + title.id, null);
    }

    public static void setGamePath(Context context, Title title, String path) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PATH + title.id, path).apply();
    }

    /** Create the slot directory only on launch, never while browsing. */
    static boolean prepareSaSaves(File game) {
        File saves = new File(game, "userfiles");
        return (saves.isDirectory() || saves.mkdir()) && saves.canWrite();
    }

    /** Validates the stored folder, or reports that none is set. */
    public static Validation validateInstalled(Context context, Title title) {
        String path = gamePath(context, title);
        if (path == null) {
            return new Validation(false, "", null);
        }
        File game = new File(path);
        if (!game.isDirectory()) {
            return new Validation(false, "The game folder is no longer available: " + path, null);
        }
        return validate(game, title);
    }

    public static Validation validate(File game, Title title) {
        List<String> missing = new ArrayList<>();
        for (String required : title.requiredFiles) {
            if (resolveCaseInsensitive(game, required) == null) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            for (Title other : Title.ALL) {
                if (other != title && other.signatureFiles.stream().allMatch(
                        file -> resolveCaseInsensitive(game, file) != null)) {
                    return new Validation(false,
                            "This folder contains " + other.name + ", not " + title.name + ".", missing);
                }
            }
            return new Validation(false,
                    "Game data is incomplete. Missing " + missing.size() + " required file(s).", missing);
        }
        return new Validation(true, "", null);
    }

    /** Finds a slash-separated path whose components match ignoring case. */
    static File resolveCaseInsensitive(File root, String relative) {
        File current = root;
        for (String part : relative.split("/")) {
            File next = new File(current, part);
            if (next.exists()) {
                current = next;
                continue;
            }
            String[] entries = current.list();
            if (entries == null) {
                return null;
            }
            File found = null;
            for (String name : entries) {
                if (name.equalsIgnoreCase(part)) {
                    found = new File(current, name);
                    break;
                }
            }
            if (found == null) {
                return null;
            }
            current = found;
        }
        return current.exists() ? current : null;
    }

    public static String folderName(String path) {
        if (path == null) {
            return "";
        }
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int slash = p.lastIndexOf('/');
        return slash >= 0 ? p.substring(slash + 1) : p;
    }
}
