package com.regta3.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;
import android.util.AtomicFile;
import android.util.Log;

import androidx.documentfile.provider.DocumentFile;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Copies local Android driver packages into immutable app-private directories. */
final class DriverPackages {
    private static final String PREFERENCE = "vulkan_driver_";
    private static final String STATUS = "vulkan_driver_status";
    private static final String INDEX = "import.json";
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_DEPTH = 8;
    private static final int MAX_METADATA = 64 * 1024;
    private static final long MAX_BYTES = 192L * 1024 * 1024;
    private static final String FILE_NAME = "[a-zA-Z0-9._+-]+\\.so";
    private static final String PACKAGE_ID = "[a-f0-9-]{36}";

    static final class Driver {
        final String id;
        final File directory;
        final String name;
        final String library;

        Driver(String id, File directory, String name, String library) {
            this.id = id;
            this.directory = directory;
            this.name = name;
            this.library = library;
        }
    }

    static final class Status {
        final String state;
        final String id;
        final String device;

        Status(String state, String id, String device) {
            this.state = state;
            this.id = id;
            this.device = device;
        }

        boolean failedFor(String driverId) {
            return driverId.equals(id) && ("pending".equals(state) || "fallback".equals(state));
        }
    }

    private DriverPackages() {}

    static boolean supported(Context context) {
        if (Build.VERSION.SDK_INT < 28 || !android.os.Process.is64Bit()
                || Build.SUPPORTED_ABIS.length == 0 || !Build.SUPPORTED_ABIS[0].equals("arm64-v8a")
                || !new File(context.getApplicationInfo().nativeLibraryDir, "libadrenotools.so").isFile()) {
            return false;
        }
        String hardware = Build.HARDWARE.toLowerCase(Locale.ROOT);
        return new File("/vendor/lib64/hw/vulkan.adreno.so").isFile() || hardware.contains("qcom")
                || (Build.VERSION.SDK_INT >= 31 && Build.SOC_MANUFACTURER.equalsIgnoreCase("Qualcomm"));
    }

    static String selectedId(SharedPreferences prefs, Title title) {
        return prefs.getString(PREFERENCE + title.id, "");
    }

    static void select(SharedPreferences prefs, Title title, String id) {
        prefs.edit().putString(PREFERENCE + title.id, id).apply();
    }

    static List<Driver> list(Context context) {
        List<Driver> result = new ArrayList<>();
        File[] entries = root(context).listFiles();
        if (entries != null) {
            for (File entry : entries) {
                Driver driver = find(context, entry.getName());
                if (driver != null) {
                    result.add(driver);
                }
            }
        }
        result.sort(Comparator.comparing(driver -> driver.name, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    static Driver find(Context context, String id) {
        if (id == null || !id.matches(PACKAGE_ID)) {
            return null;
        }
        File dir = new File(root(context), id);
        try {
            JSONObject index = object(new File(dir, INDEX));
            String library = index.getString("library");
            if (library.matches(FILE_NAME) && new File(dir, library).isFile()) {
                return new Driver(id, dir, index.getString("name"), library);
            }
        } catch (IOException | JSONException ignored) {
            // An incomplete import never becomes selectable.
        }
        return null;
    }

    static Driver importFrom(Context context, Uri uri, boolean folder) throws IOException {
        File root = root(context);
        if (!root.isDirectory() && !root.mkdirs()) {
            throw new IOException("Could not create driver storage");
        }
        String id = UUID.randomUUID().toString();
        File staging = new File(root, "." + id);
        if (!staging.mkdir()) {
            throw new IOException("Could not stage driver package");
        }
        try {
            Importer importer = new Importer(context, staging);
            if (folder) {
                DocumentFile document = DocumentFile.fromTreeUri(context, uri);
                if (document == null || !document.isDirectory()) {
                    throw new IOException("Could not read the selected driver folder");
                }
                importer.copyFolder(document, staging, 0);
            } else {
                importer.copyZip(uri);
            }

            File manifest = importer.metadata;
            String name;
            File library;
            if (manifest != null) {
                JSONObject options = object(manifest);
                String filename = options.getString("libraryName");
                if (!filename.matches(FILE_NAME)) {
                    throw new IOException("Invalid Vulkan library name in meta.json");
                }
                int minApi = options.optInt("minApi", 28);
                if (minApi > Build.VERSION.SDK_INT) {
                    throw new IOException("Driver requires Android API " + minApi);
                }
                library = new File(manifest.getParentFile(), filename);
                name = options.optString("name", filename).trim();
                String version = options.optString("packageVersion").trim();
                if (!version.isEmpty() && !name.endsWith(" " + version) && !name.equals(version)) {
                    name += " " + version;
                }
            } else {
                List<File> candidates = new ArrayList<>();
                for (File file : importer.libraries) {
                    if (file.getName().startsWith("libvulkan") || file.getName().startsWith("vulkan.")) {
                        candidates.add(file);
                    }
                }
                if (candidates.isEmpty() && importer.libraries.size() == 1) {
                    candidates = importer.libraries;
                }
                if (candidates.size() != 1) {
                    throw new IOException("Choose a package with one Vulkan library or a meta.json file");
                }
                library = candidates.get(0);
                name = library.getName();
            }

            validateLibrary(library);
            File bundle = library.getParentFile();
            for (File sibling : importer.libraries) {
                if (sibling.getParentFile().equals(bundle)) {
                    validateLibrary(sibling);
                }
            }

            String label = name.isEmpty() ? library.getName() : name.replaceAll("[\\p{Cntrl}]", " ");
            label = label.substring(0, Math.min(100, label.length()));
            JSONObject index = new JSONObject().put("name", label).put("library", library.getName());
            Files.write(new File(bundle, INDEX).toPath(), index.toString().getBytes(StandardCharsets.UTF_8));
            File installed = new File(root, id);
            if (!bundle.renameTo(installed)) {
                throw new IOException("Could not install the imported driver");
            }
            return new Driver(id, installed, label, library.getName());
        } catch (JSONException e) {
            throw new IOException("Invalid driver meta.json", e);
        } finally {
            deleteTree(staging);
        }
    }

    static void remove(Driver driver) throws IOException {
        deleteTree(driver.directory);
        if (driver.directory.exists()) {
            throw new IOException("Could not remove the imported driver");
        }
    }

    static Status status(Context context, Title title) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                List<String> lines = Files.readAllLines(
                        new File(GameFolders.configDir(context, title), STATUS).toPath());
                if (lines.size() >= 3) {
                    return new Status(lines.get(0), lines.get(1), lines.get(2));
                }
            } catch (IOException ignored) {
            }
        }
        return new Status("", "", "");
    }

    static void retry(Context context, Title title) {
        new File(GameFolders.configDir(context, title), STATUS).delete();
    }

    static void prepareLaunch(Context context, Title title, Renderer renderer, String id) {
        if (renderer != Renderer.VULKAN || Build.VERSION.SDK_INT < 26) {
            return;
        }
        try {
            File config = GameFolders.configDir(context, title);
            if (!config.isDirectory() && !config.mkdirs()) {
                throw new IOException("Could not create Vulkan startup directory");
            }
            File state = new File(config, STATUS);
            Os.setenv("RE3_VK_STATUS", state.getAbsolutePath(), true);
            Driver driver = supported(context) ? find(context, id) : null;
            if (driver == null) {
                return;
            }
            Os.setenv("RE3_VK_DRIVER_ID", driver.id, true);
            if (status(context, title).failedFor(driver.id)) {
                Os.setenv("RE3_VK_RECOVERED", "1", true);
                writeStatus(state, "fallback", driver.id);
                return;
            }

            // Write the marker before the render thread can execute imported code.
            writeStatus(state, "pending", driver.id);
            Os.setenv("RE3_VK_DRIVER_LIB", driver.library, true);
            Os.setenv("RE3_VK_HOOK_DIR", context.getApplicationInfo().nativeLibraryDir, true);
            Os.setenv("RE3_VK_TEMP_DIR", context.getCodeCacheDir().getAbsolutePath() + "/", true);
            Os.setenv("RE3_VK_DRIVER_DIR", driver.directory.getAbsolutePath() + "/", true);
        } catch (IOException | ErrnoException e) {
            Log.w("VulkanDriver", "Could not prepare driver launch", e);
        }
    }

    private static void writeStatus(File file, String state, String id) throws IOException {
        AtomicFile atomicFile = new AtomicFile(file);
        FileOutputStream stream = atomicFile.startWrite();
        try {
            stream.write((state + "\n" + id + "\n\n").getBytes(StandardCharsets.UTF_8));
            atomicFile.finishWrite(stream);
        } catch (IOException e) {
            atomicFile.failWrite(stream);
            throw e;
        }
    }

    private static JSONObject object(File file) throws IOException, JSONException {
        if (!file.isFile() || file.length() > MAX_METADATA) {
            throw new IOException("Missing or oversized driver metadata");
        }
        return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    private static void validateLibrary(File library) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(library, "r")) {
            if (file.length() < 64 || file.readInt() != 0x7f454c46
                    || file.readUnsignedByte() != 2 || file.readUnsignedByte() != 1) {
                throw new IOException("Driver must be a 64-bit Android ELF library");
            }
            file.seek(16);
            if (file.readUnsignedShort() != 0x0300 || file.readUnsignedShort() != 0xb700) {
                throw new IOException("Driver must be an ARM64 shared library");
            }
        }
    }

    private static File root(Context context) {
        return new File(context.getFilesDir(), "vulkan-drivers");
    }

    private static void deleteTree(File directory) {
        File[] children = directory.listFiles();
        if (children != null) {
            for (File file : children) {
                deleteTree(file);
            }
        }
        directory.delete();
    }

    private static final class Importer {
        final Context context;
        final File staging;
        final List<File> libraries = new ArrayList<>();
        final byte[] buffer = new byte[32 * 1024];
        File metadata;
        int entries;
        long bytes;

        Importer(Context context, File staging) {
            this.context = context;
            this.staging = staging;
        }

        void copyZip(Uri uri) throws IOException {
            try (InputStream input = open(uri); ZipInputStream zip = new ZipInputStream(input)) {
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null; zip.closeEntry()) {
                    checkEntry();
                    String name = entry.getName();
                    if (entry.isDirectory() && name.endsWith("/")) {
                        name = name.substring(0, name.length() - 1);
                    }
                    String[] parts = name.split("/", -1);
                    if (parts.length > MAX_DEPTH) {
                        throw new IOException("Driver package has too many nested folders");
                    }
                    for (String part : parts) {
                        validateEntryName(part);
                    }
                    if (!entry.isDirectory()) {
                        copyFile(zip, new File(staging, name), true);
                    } else if (zip.read() != -1) {
                        throw new IOException("Invalid ZIP directory entry");
                    }
                }
            }
        }

        void copyFolder(DocumentFile directory, File destination, int depth) throws IOException {
            if (depth >= MAX_DEPTH) {
                throw new IOException("Driver package has too many nested folders");
            }
            for (DocumentFile document : directory.listFiles()) {
                checkEntry();
                String name = document.getName();
                validateEntryName(name);
                File child = new File(destination, name);
                if (document.isDirectory()) {
                    copyFolder(document, child, depth + 1);
                } else if (document.isFile() && wanted(name)) {
                    try (InputStream stream = open(document.getUri())) {
                        copyFile(stream, child, false);
                    }
                }
            }
        }

        private InputStream open(Uri uri) throws IOException {
            InputStream stream = context.getContentResolver().openInputStream(uri);
            if (stream == null) {
                throw new IOException("Could not open the selected package");
            }
            return stream;
        }

        private void checkEntry() throws IOException {
            if (++entries > MAX_ENTRIES) {
                throw new IOException("Driver package contains too many entries");
            }
        }

        private static void validateEntryName(String name) throws IOException {
            if (name == null || name.isEmpty() || name.length() > 200 || name.equals(".")
                    || name.equals("..") || name.contains("/") || name.contains("\\")
                    || name.indexOf(0) >= 0) {
                throw new IOException("Unsafe path in driver package");
            }
        }

        private static boolean wanted(String name) {
            return name.equals("meta.json") || name.matches(FILE_NAME);
        }

        private void copyFile(InputStream in, File output, boolean drainSkipped) throws IOException {
            String name = output.getName();
            if (!wanted(name)) {
                if (drainSkipped) {
                    copy(in, null, MAX_BYTES);
                }
                return;
            }
            if (output.exists() || (name.equals("meta.json") && metadata != null)) {
                throw new IOException("Driver package contains duplicate files or metadata");
            }
            File parent = output.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("Could not stage the driver");
            }
            boolean isMetadata = name.equals("meta.json");
            try (FileOutputStream stream = new FileOutputStream(output)) {
                copy(in, stream, isMetadata ? MAX_METADATA : MAX_BYTES);
            }
            if (isMetadata) {
                metadata = output;
            } else {
                libraries.add(output);
            }
        }

        private void copy(InputStream input, FileOutputStream output, long limit) throws IOException {
            long length = 0;
            for (int count; (count = input.read(buffer)) != -1; ) {
                length += count;
                bytes += count;
                if (length > limit || bytes > MAX_BYTES) {
                    throw new IOException("Driver package exceeds the import size limit");
                }
                if (output != null) {
                    output.write(buffer, 0, count);
                }
            }
        }
    }
}
