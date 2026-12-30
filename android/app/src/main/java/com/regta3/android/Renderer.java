package com.regta3.android;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.File;

public enum Renderer {
    GLES("gles", ""),
    VULKAN("vulkan", "_vk");

    private static final int VULKAN_1_0 = 1 << 22;

    public final String id;
    private final String librarySuffix;

    Renderer(String id, String librarySuffix) {
        this.id = id;
        this.librarySuffix = librarySuffix;
    }

    public static Renderer byId(String id) {
        return VULKAN.id.equals(id) ? VULKAN : GLES;
    }

    public String library(Title title) {
        // SA selects the render queue backend inside the same engine library.
        return title == Title.SA ? title.library : title.library + librarySuffix;
    }

    public boolean isAvailable(Context context, Title title) {
        if (this == GLES) {
            return true;
        }
        PackageManager pm = context.getPackageManager();
        if (!BuildConfig.WITH_VULKAN || !pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, VULKAN_1_0)) {
            return false;
        }
        // An imported Adreno driver can expose a newer API than Android reports.
        // SA checks 1.3, dynamic rendering and push descriptors on the chosen driver.
        if (title == Title.SA && !pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION,
                VULKAN_1_0 | (3 << 12)) && !DriverPackages.supported(context)) {
            return false;
        }
        File library = new File(context.getApplicationInfo().nativeLibraryDir,
                "lib" + library(title) + ".so");
        return library.isFile();
    }
}
