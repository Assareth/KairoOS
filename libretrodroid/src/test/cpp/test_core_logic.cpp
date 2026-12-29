#include "test_harness.h"

#include <chrono>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <stdexcept>
#include <string>
#include <unistd.h>
#include <vector>

#include <android/input.h>
#include <android/keycodes.h>
#include "fpssync.h"
#include "input.h"
#include "perftracker.h"
#include "utils/utils.h"
#include "../../main/cpp/vfs/vfs.h"
#include "videolayout.h"

using namespace libretrodroid;

KAIRO_TEST(perf_tracker_disabled_by_default_and_no_snapshot) {
    CorePerfTracker tracker;
    ASSERT_FALSE(tracker.isEnabled());

    const auto now = CorePerfTracker::Clock::now();
    tracker.recordStep(
        now, now, now + std::chrono::milliseconds(4),
        1, 60.0, 1.0, false, 1, 0, 60.0, true
    );
    tracker.recordVideoFrame();

    const CorePerfSnapshot snap = tracker.getSnapshot(false);
    ASSERT_FALSE(snap.valid);
}

KAIRO_TEST(perf_tracker_reports_60fps_cadence_and_work_time) {
    CorePerfTracker tracker;
    tracker.setEnabled(true);
    ASSERT_TRUE(tracker.isEnabled());

    const auto t0 = CorePerfTracker::Clock::time_point{};
    const auto stepInterval = std::chrono::microseconds(16667);
    const auto workDuration = std::chrono::microseconds(4000);

    // Emit ~0.6s of steady 60 Hz steps (36 steps) to close a 0.50s window.
    for (int i = 0; i <= 36; ++i) {
        const auto stepStart = t0 + stepInterval * i;
        tracker.recordVideoFrame();
        tracker.recordStep(
            stepStart,
            stepStart,
            stepStart + workDuration,
            1,
            60.0,
            1.0,
            false,
            1,
            0,
            90.0,
            false
        );
    }

    const CorePerfSnapshot snap = tracker.getSnapshot(true);
    ASSERT_TRUE(snap.valid);
    ASSERT_NEAR(60.0, snap.coreFps, 1.5);
    ASSERT_NEAR(60.0, snap.videoFps, 1.5);
    ASSERT_NEAR(4.0, snap.coreWorkMs, 0.2);
    ASSERT_NEAR(16.667, snap.frameTimeMs, 0.2);
}

KAIRO_TEST(video_layout_dual_screen_quad_projection) {
    VideoLayout layout(false, 0.0F, Rect(0.0F, 0.0F, 1.0F, 1.0F), V_ALIGN_CENTER);
    layout.updateScreenSize(2400, 1080);

    VideoLayout::ScreenRegion region;
    region.srcX = 0.0F;
    region.srcY = 0.0F;
    region.srcW = 1.0F;
    region.srcH = 0.5F;
    region.dstX = 0.0F;
    region.dstY = 0.0F;
    region.dstW = 0.5F;
    region.dstH = 1.0F;

    std::vector<VideoLayout::ScreenRegion> regions{region};
    layout.updateScreenRegions(regions);
    const auto snapshot = layout.getScreenRegionsSnapshot();
    ASSERT_EQ(static_cast<size_t>(1), snapshot.size());

    std::array<float, 12> verts{};
    std::array<float, 12> tex{};
    layout.buildRegionQuad(snapshot[0], verts, tex);

    // dstX=0..0.5 maps to NDC X=-1.0..0.0
    ASSERT_NEAR(-1.0, verts[0], 0.001);
    ASSERT_NEAR(0.0, verts[4], 0.001);
    // srcY=0..0.5 maps to V=0.0..0.5
    ASSERT_NEAR(0.0, tex[1], 0.001);
    ASSERT_NEAR(0.5, tex[3], 0.001);
}

KAIRO_TEST(video_layout_scale_mode_fill_covers_viewport) {
    VideoLayout layout(false, 0.0F, Rect(0.0F, 0.0F, 1.0F, 1.0F), V_ALIGN_CENTER);
    layout.updateScreenSize(2400, 1080);
    layout.updateAspectRatio(4.0F / 3.0F);
    layout.updateScaleMode(VideoLayout::SCALE_MODE_FILL);

    const auto& verts = layout.getForegroundVertices();
    const auto& tex = layout.getTextureCoordinates();

    // VideoLayout::SCALE_MODE_FILL preserves aspect ratio by scaling vertices beyond [-1, 1]
    // so OpenGL clips symmetrically while texture coordinates remain full [0, 1].
    const double expectedScaleY = (2400.0 / 1080.0) / (4.0 / 3.0); // 1.666667
    ASSERT_NEAR(-1.0, verts[0], 0.001);
    ASSERT_NEAR(1.0, verts[4], 0.001);
    ASSERT_NEAR(expectedScaleY, verts[1], 0.001);
    ASSERT_NEAR(-expectedScaleY, verts[3], 0.001);
    // Symmetric around origin and covers entire [-1, 1] viewport height
    ASSERT_NEAR(verts[1], -verts[3], 0.001);
    ASSERT_TRUE(verts[1] > 1.0F && verts[3] < -1.0F);
    // Full [0, 1] UVs preserved
    ASSERT_NEAR(0.0, tex[0], 0.001);
    ASSERT_NEAR(0.0, tex[1], 0.001);
    ASSERT_NEAR(1.0, tex[3], 0.001);
}

KAIRO_TEST(utils_read_file_as_bytes_fd_reads_once_and_rejects_invalid_fd) {
    bool threw = false;
    try {
        (void)Utils::readFileAsBytes(-1);
    } catch (const std::runtime_error&) {
        threw = true;
    }
    ASSERT_TRUE(threw);

    char tmpl[] = "/tmp/kairo_utils_test_XXXXXX";
    const int fd = mkstemp(tmpl);
    ASSERT_TRUE(fd >= 0);
    unlink(tmpl);

    const char payload[] = "KAIRO_FDSAN_SAFE_PAYLOAD";
    const size_t payloadLen = sizeof(payload) - 1;
    ASSERT_EQ(static_cast<ssize_t>(payloadLen), write(fd, payload, payloadLen));

    Utils::ReadResult result = Utils::readFileAsBytes(fd);
    ASSERT_EQ(payloadLen, result.size);
    ASSERT_TRUE(result.data != nullptr);
    ASSERT_EQ(0, std::memcmp(payload, result.data, payloadLen));
    delete[] result.data;
}

KAIRO_TEST(vfs_virtual_handles_have_independent_offsets_and_close_once) {
    char tmpl[] = "/tmp/kairo_vfs_test_XXXXXX";
    const int fd = mkstemp(tmpl);
    ASSERT_TRUE(fd >= 0);
    unlink(tmpl);

    const char payload[] = "0123456789ABCDEF";
    const size_t payloadLen = sizeof(payload) - 1;
    ASSERT_EQ(static_cast<ssize_t>(payloadLen), write(fd, payload, payloadLen));

    std::vector<VFSFile> files;
    files.emplace_back("virtual://test.bin", fd);
    VFS::getInstance().initialize(std::move(files));

    auto* h1 = VFS::open("virtual://test.bin", RETRO_VFS_FILE_ACCESS_READ, 0);
    auto* h2 = VFS::open("virtual://test.bin", RETRO_VFS_FILE_ACCESS_READ, (1u << 8));
    ASSERT_TRUE(h1 != nullptr);
    ASSERT_TRUE(h2 != nullptr);

    ASSERT_EQ(static_cast<int64_t>(payloadLen), VFS::size(h1));
    // Match retro_vfs_file_seek_impl / rfseek contract: 0 on success, -1 on error; tell() gives offset.
    ASSERT_EQ(static_cast<int64_t>(0), VFS::seek(h1, 0, RETRO_VFS_SEEK_POSITION_END));
    ASSERT_EQ(static_cast<int64_t>(payloadLen), VFS::tell(h1));
    ASSERT_EQ(static_cast<int64_t>(0), VFS::seek(h1, 10, RETRO_VFS_SEEK_POSITION_START));
    ASSERT_EQ(static_cast<int64_t>(10), VFS::tell(h1));
    ASSERT_EQ(static_cast<int64_t>(0), VFS::tell(h2));
    ASSERT_EQ(static_cast<int64_t>(-1), VFS::seek(h1, -1, RETRO_VFS_SEEK_POSITION_START));
    ASSERT_EQ(static_cast<int64_t>(10), VFS::tell(h1));

    char buf1[4]{};
    char buf2[4]{};
    ASSERT_EQ(static_cast<int64_t>(4), VFS::read(h2, buf2, 4));
    ASSERT_EQ(static_cast<int64_t>(4), VFS::read(h1, buf1, 4));
    ASSERT_EQ(0, std::memcmp("0123", buf2, 4));
    ASSERT_EQ(0, std::memcmp("ABCD", buf1, 4));
    ASSERT_EQ(static_cast<int64_t>(14), VFS::tell(h1));
    ASSERT_EQ(static_cast<int64_t>(4), VFS::tell(h2));

    ASSERT_EQ(0, VFS::close(h1));
    ASSERT_EQ(0, VFS::close(h2));
    VFS::getInstance().deinitialize();
}

KAIRO_TEST(input_bounds_checks_port_and_tracks_bitmask) {
    Input input;
    // Invalid ports must be silently ignored (no OOB write).
    input.onKeyEvent(4, AKEY_EVENT_ACTION_DOWN, AKEYCODE_BUTTON_A);
    input.onKeyEvent(99, AKEY_EVENT_ACTION_DOWN, AKEYCODE_BUTTON_B);
    input.onMotionEvent(4, Input::MOTION_SOURCE_ANALOG_LEFT, 1.0F, 1.0F);
    input.onMotionEvent(-1, Input::MOTION_SOURCE_DPAD, 1.0F, 0.0F);

    // Valid port 0 presses and releases cleanly via lock-free bitmask.
    input.onKeyEvent(0, AKEY_EVENT_ACTION_DOWN, AKEYCODE_BUTTON_A);
    ASSERT_EQ(static_cast<int16_t>(1), input.getInputState(0, RETRO_DEVICE_JOYPAD, 0, RETRO_DEVICE_ID_JOYPAD_A));
    input.onKeyEvent(0, AKEY_EVENT_ACTION_UP, AKEYCODE_BUTTON_A);
    ASSERT_EQ(static_cast<int16_t>(0), input.getInputState(0, RETRO_DEVICE_JOYPAD, 0, RETRO_DEVICE_ID_JOYPAD_A));

    input.onKeyEvent(3, AKEY_EVENT_ACTION_DOWN, AKEYCODE_BUTTON_START);
    ASSERT_EQ(static_cast<int16_t>(1), input.getInputState(3, RETRO_DEVICE_JOYPAD, 0, RETRO_DEVICE_ID_JOYPAD_START));
    input.clearAll();
    ASSERT_EQ(static_cast<int16_t>(0), input.getInputState(3, RETRO_DEVICE_JOYPAD, 0, RETRO_DEVICE_ID_JOYPAD_START));
}

KAIRO_TEST(fps_sync_prevents_catchup_spiral_under_sustained_overload_clock_mode) {
    FPSSync sync(60.0, 90.0);
    ASSERT_FALSE(sync.isUsingVSync());

    TimePoint now = TimePoint{} + std::chrono::seconds(1);
    const Duration frameRun = std::chrono::milliseconds(22);

    // Simulate 20 steps of 22ms work on a 16.67ms budget: must NEVER request >1 catch-up frame!
    for (int i = 0; i < 20; ++i) {
        const unsigned frames = sync.advanceFramesAt(now);
        if (i >= 2) {
            ASSERT_EQ(1u, frames);
        } else {
            ASSERT_TRUE(frames <= FPSSync::MAX_CATCH_UP_FRAMES);
        }
        sync.recordWorkDuration(frameRun);
        now += frameRun;
    }
}

KAIRO_TEST(fps_sync_prevents_catchup_spiral_under_sustained_overload_vsync_mode) {
    FPSSync sync(60.0, 60.0);
    ASSERT_TRUE(sync.isUsingVSync());

    TimePoint now = TimePoint{} + std::chrono::seconds(1);
    const Duration frameRun = std::chrono::milliseconds(18);

    for (int i = 0; i < 20; ++i) {
        const unsigned frames = sync.advanceFramesAt(now);
        if (i >= 2) {
            ASSERT_EQ(1u, frames);
        }
        sync.recordWorkDuration(frameRun);
        now += frameRun;
    }
}

KAIRO_TEST(fps_sync_allows_bounded_transient_catchup_for_light_core) {
    FPSSync sync(60.0, 90.0);
    TimePoint now = TimePoint{} + std::chrono::seconds(1);
    ASSERT_EQ(1u, sync.advanceFramesAt(now));
    sync.recordWorkDuration(std::chrono::milliseconds(3));
    now += std::chrono::milliseconds(16);
    ASSERT_EQ(1u, sync.advanceFramesAt(now));
    sync.recordWorkDuration(std::chrono::milliseconds(3));

    // Single 55ms OS preemption stall on a 3ms core: bounded catch-up = 2 (never 4).
    now += std::chrono::milliseconds(55);
    ASSERT_EQ(2u, sync.advanceFramesAt(now));
}

KAIRO_TEST(fps_sync_overloaded_clock_mode_reanchors_one_frame_ahead) {
    FPSSync sync(60.0, 120.0);
    ASSERT_FALSE(sync.isUsingVSync());

    const TimePoint start = std::chrono::steady_clock::now();
    ASSERT_EQ(1u, sync.advanceFramesAt(start));
    // 10.3ms work exceeds 0.45 * 16.67ms (isOverloaded() == true) while still under 16.67ms.
    sync.recordWorkDuration(std::chrono::microseconds(10300));
    // Wait past the first deadline (start + 16.67ms) to simulate a late wakeup after a spike.
    std::this_thread::sleep_for(std::chrono::milliseconds(20));
    const TimePoint lateNow = std::chrono::steady_clock::now();
    ASSERT_EQ(1u, sync.advanceFramesAt(lateNow));
    // On the buggy code (lastFrame = lateNow), wait() returned immediately (~0ms).
    // With the fix (lastFrame = lateNow + sampleInterval), wait() sleeps ~16.67ms.
    const TimePoint beforeWait = std::chrono::steady_clock::now();
    sync.wait();
    const auto waitedUs = std::chrono::duration_cast<std::chrono::microseconds>(
        std::chrono::steady_clock::now() - beforeWait
    ).count();
    ASSERT_TRUE(waitedUs >= 12000);
}

int main() {
    return kairo_test::runAll();
}
