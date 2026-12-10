package com.regta3.android;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * The engines read the user's game folder in place, so the launcher needs
 * broad storage access: "All files access" on Android 11 and newer, and the
 * legacy read/write permission before that.
 */
public final class StorageAccess {
    private StorageAccess() {
    }

    public static boolean hasFullAccess(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Starts the system flow that grants full access; result arrives in onRequestPermissionsResult or onResume. */
    public static void requestFullAccess(Activity activity, int requestCode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
            try {
                activity.startActivity(intent);
            } catch (Exception e) {
                activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + activity.getPackageName())));
            }
            return;
        }
        ActivityCompat.requestPermissions(activity,
                new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE},
                requestCode);
    }

    /** True when the folder can be read with ordinary file APIs right now. */
    public static boolean canRead(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        java.io.File dir = new java.io.File(path);
        return dir.isDirectory() && dir.canRead();
    }
}
