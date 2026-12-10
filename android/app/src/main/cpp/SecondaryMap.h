#pragma once

#include <cstdint>

namespace SecondaryMap {

constexpr int MaxMarkers = 256;

struct Marker {
    float x;
    float y;
    std::uint32_t color;
    char icon[32];
};

struct Snapshot {
    std::int32_t count;
    float x;
    float y;
    float heading;
    std::int32_t waypointIndex;
    Marker markers[MaxMarkers];
};

enum class WaypointAction { None, Place, Clear };

struct WaypointRequest {
    WaypointAction action;
    float x;
    float y;
};

bool shouldPublish();
WaypointRequest takeWaypointRequest();
void publish(const Snapshot &snapshot);

}
