#include "AndroidVulkanDriver.h"

#include <android/log.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <dlfcn.h>
#include <string>

#ifdef RE3_ADRENOTOOLS
#include <adrenotools/driver.h>
#endif

namespace AndroidVulkanDriver {

namespace {
void *loader;
bool custom;
bool fallback;
bool reported;

void report(const char *state, const char *device)
{
    const char *path = std::getenv("RE3_VK_STATUS");
    if (!path)
        return;

    std::string temp = std::string(path) + ".native";
    FILE *out = std::fopen(temp.c_str(), "w");
    if (!out)
        return;

    const char *id = std::getenv("RE3_VK_DRIVER_ID");
    std::fprintf(out, "%s\n%s\n%s\n", state, id ? id : "", device);
    if (std::fclose(out) == 0)
        std::rename(temp.c_str(), path);
}

}

bool requested()
{
    return std::getenv("RE3_VK_DRIVER_DIR") != nullptr;
}

bool openCustom()
{
#ifdef RE3_ADRENOTOOLS
    loader = adrenotools_open_libvulkan(
        RTLD_NOW | RTLD_LOCAL, ADRENOTOOLS_DRIVER_CUSTOM,
        std::getenv("RE3_VK_TEMP_DIR"), std::getenv("RE3_VK_HOOK_DIR"),
        std::getenv("RE3_VK_DRIVER_DIR"), std::getenv("RE3_VK_DRIVER_LIB"), nullptr, nullptr);
    custom = loader != nullptr;
    return custom;
#else
    return false;
#endif
}

bool openSystem()
{
    static void *systemLoader = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    loader = systemLoader;
    custom = false;
    return loader != nullptr;
}

void *symbol(const char *name)
{
    return dlsym(loader, name);
}

bool importedLibraryMapped()
{
    const char *directory = std::getenv("RE3_VK_DRIVER_DIR");
    const char *library = std::getenv("RE3_VK_DRIVER_LIB");
    if (!directory || !library)
        return false;

    std::string path = std::string(directory) + library;
    char *canonical = realpath(path.c_str(), nullptr);
    if (!canonical)
        return false;

    bool loaded = false;
    const size_t pathLength = std::strlen(canonical);
    if (FILE *maps = std::fopen("/proc/self/maps", "re")) {
        char line[2048];
        while (std::fgets(line, sizeof(line), maps)) {
            char *file = std::strchr(line, '/');
            if (file && std::strncmp(file, canonical, pathLength) == 0 &&
                file[pathLength] == '\n') {
                loaded = true;
                break;
            }
        }
        std::fclose(maps);
    }
    std::free(canonical);
    return loaded;
}

void reportReady(const VkPhysicalDeviceProperties &properties)
{
    if (reported)
        return;
    reported = true;
    const char *state = custom ? "custom"
                      : fallback || std::getenv("RE3_VK_RECOVERED") ? "fallback" : "system";
    report(state, properties.deviceName);
    __android_log_print(ANDROID_LOG_INFO, "VulkanDriver", "%s: %s (%#x)",
                        state, properties.deviceName, properties.driverVersion);
}

void reportFallback()
{
    fallback = true;
    report("fallback", "");
    __android_log_print(ANDROID_LOG_WARN, "VulkanDriver",
                        "Imported driver startup failed, retrying with the system driver");
}

}
