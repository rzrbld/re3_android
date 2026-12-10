#pragma once

#include <vulkan/vulkan.h>

namespace AndroidVulkanDriver {

bool requested();
bool openCustom();
bool openSystem();
void *symbol(const char *name);
bool importedLibraryMapped();
void reportReady(const VkPhysicalDeviceProperties &properties);
void reportFallback();

}
