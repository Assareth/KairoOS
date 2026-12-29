#include "test_harness.h"

#include <chrono>
#include <vector>

#include "perftracker.h"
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

    // Foreground quad fills entire [-1, 1] viewport
    ASSERT_NEAR(-1.0, verts[0], 0.001);
    ASSERT_NEAR(1.0, verts[4], 0.001);
    ASSERT_NEAR(-1.0, verts[1], 0.001);
    ASSERT_NEAR(1.0, verts[3], 0.001);
    // Aspect ratio cropped symmetrically along V (2400/1080 = 2.222 > 1.333)
    ASSERT_TRUE(tex[1] > 0.0F);
    ASSERT_TRUE(tex[3] < 1.0F);
    ASSERT_NEAR(tex[1], 1.0F - tex[3], 0.001);
}

int main() {
    return kairo_test::runAll();
}
