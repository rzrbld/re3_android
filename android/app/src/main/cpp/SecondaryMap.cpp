#include "SecondaryMap.h"

#include <atomic>
#include <chrono>
#include <cstddef>
#include <cstring>
#include <jni.h>
#include <mutex>

namespace {

using namespace SecondaryMap;
using Clock = std::chrono::steady_clock;
std::atomic<bool> enabled{false};
std::mutex mapMutex;
Snapshot latest{};
WaypointRequest pendingWaypoint{};
uint32_t revision = 0;

static_assert(sizeof(Marker) == 44 && offsetof(Snapshot, markers) == 20,
              "Secondary map snapshot must match the Java reader");

}

bool SecondaryMap::shouldPublish()
{
    if (!enabled.load(std::memory_order_relaxed))
        return false;
    static Clock::time_point nextUpdate;
    auto now = Clock::now();
    if (now < nextUpdate)
        return false;
    nextUpdate = now + std::chrono::milliseconds(40);
    return true;
}

WaypointRequest SecondaryMap::takeWaypointRequest()
{
    std::lock_guard<std::mutex> lock(mapMutex);
    WaypointRequest request = pendingWaypoint;
    pendingWaypoint = {};
    return request;
}

void SecondaryMap::publish(const Snapshot &snapshot)
{
    std::lock_guard<std::mutex> lock(mapMutex);
    if (enabled.load(std::memory_order_relaxed) && (snapshot.count >= 0 || latest.count >= 0)) {
        latest = snapshot;
        ++revision;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_regta3_android_SecondaryMapPresentation_setTrackingEnabled(JNIEnv *, jclass, jboolean track)
{
    std::lock_guard<std::mutex> lock(mapMutex);
    latest.count = -1;
    latest.waypointIndex = -1;
    pendingWaypoint = {};
    enabled.store(track, std::memory_order_relaxed);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_regta3_android_SecondaryMapPresentation_readSnapshot(JNIEnv *env, jclass, jobject buffer, jint previous)
{
    void *destination = env->GetDirectBufferAddress(buffer);
    if (destination == nullptr || env->GetDirectBufferCapacity(buffer) < static_cast<jlong>(sizeof(Snapshot)))
        return previous;
    std::lock_guard<std::mutex> lock(mapMutex);
    if (revision == static_cast<uint32_t>(previous))
        return previous;
    size_t bytes = offsetof(Snapshot, markers);
    if (latest.count > 0)
        bytes += latest.count * sizeof(Marker);
    std::memcpy(destination, &latest, bytes);
    return static_cast<jint>(revision);
}

extern "C" JNIEXPORT void JNICALL
Java_com_regta3_android_SecondaryMapPresentation_requestWaypoint(JNIEnv *, jclass, jboolean clear,
                                                                jfloat x, jfloat y)
{
    std::lock_guard<std::mutex> lock(mapMutex);
    if (enabled.load(std::memory_order_relaxed) && latest.count >= 0)
        pendingWaypoint = {clear ? WaypointAction::Clear : WaypointAction::Place, x, y};
}
