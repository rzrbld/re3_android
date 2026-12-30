cmake_minimum_required(VERSION 3.22)
project(re3_android C CXX ASM)

# Sources live in the workspace, outside the Gradle project. Gradle passes
# RE3_WORKSPACE; the default keeps the file usable from a plain cmake run.
if(NOT RE3_WORKSPACE)
    get_filename_component(RE3_WORKSPACE "${CMAKE_CURRENT_SOURCE_DIR}/../../../../.." ABSOLUTE)
endif()
set(DEPS "${RE3_WORKSPACE}/work/deps/src")
set(RE3_ROOT "${RE3_WORKSPACE}/work/gta3" CACHE PATH "GTA III engine tree")
set(REVC_ROOT "${RE3_WORKSPACE}/work/vc" CACHE PATH "Vice City engine tree")

set(CMAKE_CXX_STANDARD 11)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_DISABLE_FIND_PACKAGE_PkgConfig TRUE)

find_library(log-lib log)
find_library(glesv3-lib GLESv3)
find_library(egl-lib EGL)
find_library(opensles-lib OpenSLES)

# Both engines pin the same librw commit, so one shared build serves both.
set(LIBRW_PLATFORM "GL3" CACHE STRING "")
set(LIBRW_GL3_GFXLIB "SDL2" CACHE STRING "")
set(LIBRW_FORCE_GLES ON CACHE BOOL "" FORCE)
set(LIBRW_TOOLS OFF CACHE BOOL "" FORCE)
set(LIBRW_INSTALL OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)

# ---- SDL2 ------------------------------------------------------------------
set(SDL_SHARED ON CACHE BOOL "" FORCE)
set(SDL_STATIC OFF CACHE BOOL "" FORCE)
set(SDL_TEST OFF CACHE BOOL "" FORCE)
set(SDL_TESTS OFF CACHE BOOL "" FORCE)
add_subdirectory("${DEPS}/sdl2" sdl2)

# librw's FindSDL2 module is satisfied by SDL2::SDL2; these only let its
# find_package_handle_standard_args pass without touching the host pkg-config.
set(SDL2_INCLUDE_DIR "${DEPS}/sdl2/include" CACHE PATH "")
set(SDL2_LIBRARY "${DEPS}/sdl2/src/SDL.c" CACHE FILEPATH "")

# librw picks OpenGL::OpenGL, OpenGL::EGL or OpenGL::GL in that order. Make the
# first one an interface that carries the ES and EGL libraries it needs.
if(NOT TARGET OpenGL::OpenGL)
    add_library(OpenGL::OpenGL INTERFACE IMPORTED)
    set_target_properties(OpenGL::OpenGL PROPERTIES
        INTERFACE_LINK_LIBRARIES "${glesv3-lib};${egl-lib}")
endif()

# ---- OpenAL Soft -----------------------------------------------------------
set(LIBTYPE SHARED)
set(ALSOFT_UTILS OFF CACHE BOOL "" FORCE)
set(ALSOFT_NO_CONFIG_UTIL ON CACHE BOOL "" FORCE)
set(ALSOFT_EXAMPLES OFF CACHE BOOL "" FORCE)
set(ALSOFT_TESTS OFF CACHE BOOL "" FORCE)
set(ALSOFT_INSTALL OFF CACHE BOOL "" FORCE)
set(ALSOFT_INSTALL_CONFIG OFF CACHE BOOL "" FORCE)
set(ALSOFT_INSTALL_HRTF_DATA OFF CACHE BOOL "" FORCE)
set(ALSOFT_INSTALL_AMBDEC_PRESETS OFF CACHE BOOL "" FORCE)
set(ALSOFT_UPDATE_BUILD_VERSION OFF CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_OPENSL ON CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_AAUDIO ON CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_SDL2 OFF CACHE BOOL "" FORCE)
set(ALSOFT_BACKEND_WAVE OFF CACHE BOOL "" FORCE)
add_subdirectory("${DEPS}/openal-soft" openal)

# ---- mpg123 ----------------------------------------------------------------
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(BUILD_LIBOUT123 OFF CACHE BOOL "" FORCE)
set(MPG123_LIB_ONLY ON CACHE BOOL "" FORCE)
add_subdirectory("${DEPS}/mpg123/ports/cmake" mpg123)

# ---- librw -----------------------------------------------------------------
add_subdirectory("${RE3_ROOT}/vendor/librw" librw)
target_link_libraries(librw PRIVATE ${log-lib} ${CMAKE_DL_LIBS})
# One VAO per model instead of ~20 attribute calls per draw; GLES 3 core.
target_compile_definitions(librw PUBLIC RW_GL_USE_VAOS)
target_include_directories(librw PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
# Keep the uniform-buffer path opt-in until relaunch and extended gameplay
# validation passes; the ordinary uniform path is the recovery default.

# ---- Engines ---------------------------------------------------------------
# Each engine's src/CMakeLists.txt is driven by EXECUTABLE and PROJECT, which
# the upstream top-level files set. On Android the targets are shared
# libraries whose SDL_main is found by the SDL Java activity.
option(RE3_ANDROID_PROFILE "Collect thread, frame and streaming diagnostics in the title directory" OFF)
function(re3_add_engine ROOT EXEC NAME)
    set(EXECUTABLE "${EXEC}")
    set(PROJECT "${NAME}")
    set(${NAME}_AUDIO "OAL")
    set(${NAME}_WITH_OPUS OFF)
    set(${NAME}_WITH_LIBSNDFILE OFF)
    set(${NAME}_WITH_SANITIZERS OFF)
    set(${NAME}_WITH_ASAN OFF)
    set(${NAME}_INSTALL OFF)
    if(NOT COMMAND ${NAME}_platform_target)
        function(${NAME}_platform_target)
        endfunction()
    endif()
    add_subdirectory("${ROOT}/src" "${EXEC}")
    if(RE3_ANDROID_PROFILE)
        target_compile_definitions(${EXEC} PRIVATE RE3_ANDROID_PROFILE)
    endif()
    target_sources(${EXEC} PRIVATE "${CMAKE_CURRENT_FUNCTION_LIST_DIR}/SecondaryMap.cpp")
    # The engine's own shaders must fit the same GLES uniform budget as librw's.
    if(NOT EXECUTABLE MATCHES "_vk$")
        target_compile_definitions(${EXEC} PRIVATE LIBRW_FORCE_GLES)
    endif()
    target_link_libraries(${EXEC} PRIVATE ${log-lib})
    target_include_directories(${EXEC} PRIVATE "${ROOT}" "${CMAKE_CURRENT_FUNCTION_LIST_DIR}")
    target_include_directories(${EXEC} PRIVATE
        "${DEPS}/mpg123/src/include" "${CMAKE_BINARY_DIR}/mpg123/src")
endfunction()

re3_add_engine("${RE3_ROOT}" re3 RE3)
re3_add_engine("${REVC_ROOT}" reVC REVC)

option(RE3_WITH_VULKAN "Build the experimental Vulkan renderer" OFF)
if(RE3_WITH_VULKAN)
    set(LIBRW_VK_ROOT "${RE3_ROOT}/vendor/librw")
    add_library(librw_vk SHARED
        "${LIBRW_VK_ROOT}/args.h"
        "${LIBRW_VK_ROOT}/rw.h"
        "${LIBRW_VK_ROOT}/src/anim.cpp"
        "${LIBRW_VK_ROOT}/src/base.cpp"
        "${LIBRW_VK_ROOT}/src/bmp.cpp"
        "${LIBRW_VK_ROOT}/src/camera.cpp"
        "${LIBRW_VK_ROOT}/src/charset.cpp"
        "${LIBRW_VK_ROOT}/src/clump.cpp"
        "${LIBRW_VK_ROOT}/src/engine.cpp"
        "${LIBRW_VK_ROOT}/src/error.cpp"
        "${LIBRW_VK_ROOT}/src/frame.cpp"
        "${LIBRW_VK_ROOT}/src/geometry.cpp"
        "${LIBRW_VK_ROOT}/src/geoplg.cpp"
        "${LIBRW_VK_ROOT}/src/hanim.cpp"
        "${LIBRW_VK_ROOT}/src/image.cpp"
        "${LIBRW_VK_ROOT}/src/light.cpp"
        "${LIBRW_VK_ROOT}/src/matfx.cpp"
        "${LIBRW_VK_ROOT}/src/pipeline.cpp"
        "${LIBRW_VK_ROOT}/src/plg.cpp"
        "${LIBRW_VK_ROOT}/src/png.cpp"
        "${LIBRW_VK_ROOT}/src/prim.cpp"
        "${LIBRW_VK_ROOT}/src/raster.cpp"
        "${LIBRW_VK_ROOT}/src/render.cpp"
        "${LIBRW_VK_ROOT}/src/skin.cpp"
        "${LIBRW_VK_ROOT}/src/texture.cpp"
        "${LIBRW_VK_ROOT}/src/tga.cpp"
        "${LIBRW_VK_ROOT}/src/tristrip.cpp"
        "${LIBRW_VK_ROOT}/src/userdata.cpp"
        "${LIBRW_VK_ROOT}/src/uvanim.cpp"
        "${LIBRW_VK_ROOT}/src/world.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d8.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d8matfx.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d8render.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d8skin.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d9.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d9matfx.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d9render.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d9skin.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3d.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3ddevice.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3dimmed.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/d3drender.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/xbox.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/xboxmatfx.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/xboxskin.cpp"
        "${LIBRW_VK_ROOT}/src/d3d/xboxvfmt.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3device.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3count.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3immed.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3matfx.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3pipe.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3raster.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3render.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3shader.cpp"
        "${LIBRW_VK_ROOT}/src/gl/gl3skin.cpp"
        "${LIBRW_VK_ROOT}/src/gl/wdgl.cpp"
        "${LIBRW_VK_ROOT}/src/gl/glad/glad.c"
        "${LIBRW_VK_ROOT}/src/ps2/pds.cpp"
        "${LIBRW_VK_ROOT}/src/ps2/ps2.cpp"
        "${LIBRW_VK_ROOT}/src/ps2/ps2device.cpp"
        "${LIBRW_VK_ROOT}/src/ps2/ps2matfx.cpp"
        "${LIBRW_VK_ROOT}/src/ps2/ps2raster.cpp"
        "${LIBRW_VK_ROOT}/src/ps2/ps2skin.cpp"
        "${LIBRW_VK_ROOT}/src/lodepng/lodepng.cpp"
        "${LIBRW_VK_ROOT}/src/vk/vkdevice.cpp")
    # Both engines use the same loader and per-title driver recovery protocol.
    add_library(android_vk_driver STATIC AndroidVulkanDriver.cpp)
    target_include_directories(android_vk_driver PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
    target_link_libraries(librw_vk PRIVATE android_vk_driver)
    target_include_directories(librw_vk PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
    target_compile_definitions(librw_vk PRIVATE VK_USE_PLATFORM_ANDROID_KHR)
    if(ANDROID_ABI STREQUAL "arm64-v8a")
        add_subdirectory("${RE3_WORKSPACE}/android/third_party/libadrenotools" adrenotools)
        foreach(target adrenotools linkernsbypass hook_impl)
            target_compile_features(${target} PRIVATE cxx_std_17)
        endforeach()
        target_link_libraries(android_vk_driver PRIVATE adrenotools)
        target_compile_definitions(android_vk_driver PRIVATE RE3_ADRENOTOOLS)
        add_dependencies(android_vk_driver main_hook)
    endif()
    add_library(librw_vk::librw ALIAS librw_vk)
    target_include_directories(librw_vk INTERFACE "${LIBRW_VK_ROOT}")
    find_package(Python3 COMPONENTS Interpreter REQUIRED)
    file(GLOB VK_SHADER_SOURCES CONFIGURE_DEPENDS
        "${LIBRW_VK_ROOT}/src/vk/shaders/*.vert"
        "${LIBRW_VK_ROOT}/src/vk/shaders/*.frag")
    set(VK_SHADER_OUTPUT "${CMAKE_CURRENT_BINARY_DIR}/vk_shaders/spv.inc")
    add_custom_command(OUTPUT "${VK_SHADER_OUTPUT}"
        COMMAND ${Python3_EXECUTABLE} "${RE3_WORKSPACE}/scripts/compile-vulkan-shaders.py"
            --glslc "${ANDROID_NDK}/shader-tools/linux-x86_64/glslc"
            --source "${LIBRW_VK_ROOT}/src/vk/shaders"
            --output "${VK_SHADER_OUTPUT}"
        DEPENDS ${VK_SHADER_SOURCES} "${RE3_WORKSPACE}/scripts/compile-vulkan-shaders.py"
        COMMENT "Generating Vulkan SPIR-V shaders")
    add_custom_target(vk_shaders DEPENDS "${VK_SHADER_OUTPUT}")
    add_dependencies(librw_vk vk_shaders)
    target_include_directories(librw_vk PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/vk_shaders")
    target_compile_definitions(librw_vk
        PUBLIC RW_VULKAN LIBRW_SDL2
        PRIVATE LODEPNG_NO_COMPILE_CPP
            "$<IF:$<CONFIG:DEBUG>,DEBUG,NDEBUG>")
    target_link_libraries(librw_vk
        PUBLIC SDL2::SDL2
        PRIVATE ${log-lib} ${CMAKE_DL_LIBS})
    target_link_options(librw_vk PRIVATE "-Wl,--no-undefined")
    if(CMAKE_CXX_COMPILER_ID STREQUAL "GNU" OR CMAKE_CXX_COMPILER_ID STREQUAL "Clang")
        target_compile_options(librw_vk PRIVATE -Wall -Wextra -Wdouble-promotion -Wpedantic)
        target_link_libraries(librw_vk PRIVATE m)
    endif()
    set_target_properties(librw_vk PROPERTIES
        C_STANDARD 11 C_EXTENSIONS OFF C_STANDARD_REQUIRED ON
        CXX_STANDARD 11 C_EXTENSIONS OFF CXX_STANDARD_REQUIRED ON
        PREFIX "")

    set(RE3_LIBRW_TARGET librw_vk::librw)
    re3_add_engine("${RE3_ROOT}" re3_vk RE3)
    re3_add_engine("${REVC_ROOT}" reVC_vk REVC)

endif()

# SA uses its own RenderWare backends and the same SDL2 and OpenAL as re3.
set(SA_ROOT "${RE3_WORKSPACE}/work/sa")
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(GTASA_PORT_ARCH aarch64)
else()
    set(GTASA_PORT_ARCH x86_64)
endif()
add_subdirectory("${SA_ROOT}/port/linux" sa)
target_include_directories(gtasa_renderer PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_sources(gta_sa PRIVATE SecondaryMap.cpp)
target_include_directories(gtasa_platform PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
if(RE3_WITH_VULKAN)
    target_include_directories(gtasa_rq_vulkan PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
    target_compile_definitions(gtasa_rq_vulkan PRIVATE VK_NO_PROTOTYPES VK_USE_PLATFORM_ANDROID_KHR)
    target_link_libraries(gta_sa PRIVATE android_vk_driver)
endif()
