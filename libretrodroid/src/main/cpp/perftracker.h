/*
 * perftracker.h
 *
 * Lightweight, allocation-free core performance tracker for LibretroDroid.
 * Measures actual emulation core cadence (retro_run steps, non-duplicate video
 * frames, pure core work time, step-to-step interval, and 1% low) directly on
 * the GLThread — strictly independent of Android SurfaceFlinger presentation.
 *
 * Fast-path overhead when disabled is a single relaxed atomic load.
 */

#ifndef LIBRETRODROID_PERFTRACKER_H
#define LIBRETRODROID_PERFTRACKER_H

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cstddef>
#include <cstdint>
#include <mutex>

namespace libretrodroid {

struct CorePerfSnapshot {
    static constexpr size_t HISTORY_SIZE = 48;

    double coreFps = 0.0;
    double videoFps = 0.0;
    double contentFps = 0.0;
    double emulationSpeedPct = 0.0;
    double frameTimeMs = 0.0;       // Mean step-to-step interval (core cadence, not SurfaceFlinger)
    double frameTimeMaxMs = 0.0;    // Worst step-to-step interval in window
    double coreWorkMs = 0.0;        // Mean pure core+render execution time (excl. wait/swap)
    double coreWorkMaxMs = 0.0;     // Worst pure core+render execution time in window
    double onePercentLowFps = 0.0;  // 1000 / p99 step interval over last <=120 steps
    double screenRefreshRate = 60.0;
    int frameSpeed = 1;
    int audioDropouts = 0;
    bool usingVSync = false;
    bool soundPaced = false;
    bool valid = false;
    uint32_t sampleSeq = 0;
    uint32_t historyCount = 0;
    std::array<float, HISTORY_SIZE> frameTimeHistory {};
};

class CorePerfTracker {
public:
    using Clock = std::chrono::steady_clock;
    using TimePoint = Clock::time_point;

    static constexpr double WINDOW_SECONDS = 0.50;
    static constexpr double GAP_RESET_MS = 500.0;
    static constexpr size_t PERCENTILE_RING_SIZE = 120;
    static constexpr size_t HISTORY_SIZE = CorePerfSnapshot::HISTORY_SIZE;

    bool isEnabled() const {
        return enabled_.load(std::memory_order_relaxed);
    }

    void setEnabled(bool enabled) {
        bool wasEnabled = enabled_.exchange(enabled, std::memory_order_relaxed);
        if (wasEnabled != enabled) {
            std::lock_guard<std::mutex> lock(snapshotMutex_);
            resetLocked(enabled);
        }
    }

    void resetWindow() {
        resetPending_.store(true, std::memory_order_relaxed);
    }

    void recordVideoFrame() {
        if (!isEnabled()) return;
        windowVideoFrames_.fetch_add(1, std::memory_order_relaxed);
    }

    void recordStep(
        TimePoint stepStart,
        TimePoint workStart,
        TimePoint workEnd,
        unsigned int coreRuns,
        double contentFps,
        double framesPerRun,
        bool soundPaced,
        unsigned int frameSpeed,
        int audioDropouts,
        double screenRefreshRate,
        bool usingVSync
    ) {
        if (!isEnabled()) return;

        if (resetPending_.exchange(false, std::memory_order_relaxed)) {
            resetGlState();
        }

        const double workMs =
            std::chrono::duration<double, std::milli>(workEnd - workStart).count();

        if (!hasLastStep_) {
            hasLastStep_ = true;
            lastStepStart_ = stepStart;
            windowStart_ = stepStart;
            windowVideoFrames_.store(0, std::memory_order_relaxed);
            return;
        }

        const double stepIntervalMs =
            std::chrono::duration<double, std::milli>(stepStart - lastStepStart_).count();
        lastStepStart_ = stepStart;

        // Ignore pauses, background switches, or loading freezes so metrics reflect active gameplay.
        if (stepIntervalMs <= 0.0 || stepIntervalMs > GAP_RESET_MS) {
            resetGlState();
            hasLastStep_ = true;
            lastStepStart_ = stepStart;
            windowStart_ = stepStart;
            windowVideoFrames_.store(0, std::memory_order_relaxed);
            return;
        }

        windowSteps_++;
        windowCoreRuns_ += coreRuns;
        windowStepIntervalSumMs_ += stepIntervalMs;
        windowCoreWorkSumMs_ += workMs;
        if (stepIntervalMs > windowStepIntervalMaxMs_) windowStepIntervalMaxMs_ = stepIntervalMs;
        if (workMs > windowCoreWorkMaxMs_) windowCoreWorkMaxMs_ = workMs;

        // Ring buffers (allocation-free)
        ringIntervalsMs_[ringIndex_] = static_cast<float>(stepIntervalMs);
        ringIndex_ = (ringIndex_ + 1) % PERCENTILE_RING_SIZE;
        if (ringCount_ < PERCENTILE_RING_SIZE) ringCount_++;

        historyRingMs_[historyIndex_] = static_cast<float>(stepIntervalMs);
        historyIndex_ = (historyIndex_ + 1) % HISTORY_SIZE;
        if (historyCount_ < HISTORY_SIZE) historyCount_++;

        const double elapsedSec =
            std::chrono::duration<double>(stepStart - windowStart_).count();
        if (elapsedSec >= WINDOW_SECONDS && windowSteps_ > 0) {
            const uint32_t videoFrames = windowVideoFrames_.exchange(0, std::memory_order_relaxed);
            const double coreFps = static_cast<double>(windowCoreRuns_) / elapsedSec;
            const double videoFps = static_cast<double>(videoFrames) / elapsedSec;
            const double effectiveFps = soundPaced ? (coreFps * framesPerRun) : coreFps;
            const double speedPct =
                contentFps > 0.0 ? (effectiveFps / contentFps) * 100.0 : 0.0;
            const double meanStepMs = windowStepIntervalSumMs_ / static_cast<double>(windowSteps_);
            const double meanWorkMs = windowCoreWorkSumMs_ / static_cast<double>(windowSteps_);
            const double onePercentLow = computeOnePercentLowFps();

            {
                std::lock_guard<std::mutex> lock(snapshotMutex_);
                snapshot_.coreFps = coreFps;
                snapshot_.videoFps = videoFps;
                snapshot_.contentFps = contentFps;
                snapshot_.emulationSpeedPct = speedPct;
                snapshot_.frameTimeMs = meanStepMs;
                snapshot_.frameTimeMaxMs = windowStepIntervalMaxMs_;
                snapshot_.coreWorkMs = meanWorkMs;
                snapshot_.coreWorkMaxMs = windowCoreWorkMaxMs_;
                snapshot_.onePercentLowFps = onePercentLow;
                snapshot_.screenRefreshRate = screenRefreshRate;
                snapshot_.frameSpeed = static_cast<int>(frameSpeed);
                snapshot_.audioDropouts = audioDropouts;
                snapshot_.usingVSync = usingVSync;
                snapshot_.soundPaced = soundPaced;
                snapshot_.valid = true;
                snapshot_.sampleSeq++;
                snapshot_.historyCount = static_cast<uint32_t>(historyCount_);

                // Copy history oldest -> newest
                const size_t start = historyCount_ < HISTORY_SIZE ? 0 : historyIndex_;
                for (size_t i = 0; i < historyCount_; ++i) {
                    snapshot_.frameTimeHistory[i] = historyRingMs_[(start + i) % HISTORY_SIZE];
                }
            }

            // Reset window accumulators (keep ring buffers for continuous 1% low & sparkline)
            windowStart_ = stepStart;
            windowSteps_ = 0;
            windowCoreRuns_ = 0;
            windowStepIntervalSumMs_ = 0.0;
            windowStepIntervalMaxMs_ = 0.0;
            windowCoreWorkSumMs_ = 0.0;
            windowCoreWorkMaxMs_ = 0.0;
        }
    }

    CorePerfSnapshot getSnapshot(bool includeHistory) const {
        std::lock_guard<std::mutex> lock(snapshotMutex_);
        if (includeHistory) {
            return snapshot_;
        }
        CorePerfSnapshot copy = snapshot_;
        copy.historyCount = 0;
        return copy;
    }

private:
    void resetLocked(bool clearAll) {
        snapshot_ = CorePerfSnapshot {};
        resetPending_.store(true, std::memory_order_relaxed);
        if (!clearAll) {
            windowVideoFrames_.store(0, std::memory_order_relaxed);
        }
    }

    void resetGlState() {
        hasLastStep_ = false;
        windowSteps_ = 0;
        windowCoreRuns_ = 0;
        windowVideoFrames_.store(0, std::memory_order_relaxed);
        windowStepIntervalSumMs_ = 0.0;
        windowStepIntervalMaxMs_ = 0.0;
        windowCoreWorkSumMs_ = 0.0;
        windowCoreWorkMaxMs_ = 0.0;
        ringIndex_ = 0;
        ringCount_ = 0;
        historyIndex_ = 0;
        historyCount_ = 0;
    }

    double computeOnePercentLowFps() const {
        if (ringCount_ == 0) return 0.0;
        std::array<float, PERCENTILE_RING_SIZE> sorted {};
        std::copy_n(ringIntervalsMs_.begin(), ringCount_, sorted.begin());
        const size_t p99Index = std::min(ringCount_ - 1, (ringCount_ * 99) / 100);
        std::nth_element(sorted.begin(), sorted.begin() + p99Index, sorted.begin() + ringCount_);
        const double p99Ms = static_cast<double>(sorted[p99Index]);
        return p99Ms > 0.01 ? (1000.0 / p99Ms) : 0.0;
    }

    std::atomic<bool> enabled_ { false };
    std::atomic<bool> resetPending_ { false };
    std::atomic<uint32_t> windowVideoFrames_ { 0 };

    // GLThread-only state (never contended)
    bool hasLastStep_ = false;
    TimePoint lastStepStart_ {};
    TimePoint windowStart_ {};
    uint32_t windowSteps_ = 0;
    uint32_t windowCoreRuns_ = 0;
    double windowStepIntervalSumMs_ = 0.0;
    double windowStepIntervalMaxMs_ = 0.0;
    double windowCoreWorkSumMs_ = 0.0;
    double windowCoreWorkMaxMs_ = 0.0;

    std::array<float, PERCENTILE_RING_SIZE> ringIntervalsMs_ {};
    size_t ringIndex_ = 0;
    size_t ringCount_ = 0;

    std::array<float, HISTORY_SIZE> historyRingMs_ {};
    size_t historyIndex_ = 0;
    size_t historyCount_ = 0;

    // Lightweight snapshot lock (never nested with coreLock)
    mutable std::mutex snapshotMutex_;
    CorePerfSnapshot snapshot_ {};
};

} // namespace libretrodroid

#endif // LIBRETRODROID_PERFTRACKER_H
