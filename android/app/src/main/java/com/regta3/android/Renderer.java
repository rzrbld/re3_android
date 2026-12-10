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
        return title.library + librarySuffix;
    }

    public boolean isAvailable(Context context, Title title) {
        if (this == GLES) {
            return true;
        }
        PackageManager pm = context.getPackageManager();
        if (!pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, VULKAN_1_0)) {
            return false;
        }
        File library = new File(context.getApplicationInfo().nativeLibraryDir,
                "lib" + library(title) + ".so");
        return library.isFile();
    }
}
