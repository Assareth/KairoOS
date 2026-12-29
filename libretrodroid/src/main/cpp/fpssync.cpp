/*
 *     Copyright (C) 2019  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include <algorithm>
#include <cmath>
#include "fpssync.h"
#include "log.h"

namespace libretrodroid {

unsigned FPSSync::advanceFrames() {
    return advanceFramesAt(std::chrono::steady_clock::now());
}

bool FPSSync::isOverloaded() const {
    if (!hasWorkSample_) {
        return false;
    }
    const double budgetNs = static_cast<double>(useVSync ? screenInterval.count() : sampleInterval.count());
    return emaWorkNs_ >= budgetNs * OVERLOAD_EMA_RATIO || consecutiveSlowSteps_ >= 2;
}

void FPSSync::recordWorkDuration(Duration workDuration) {
    const double workNs = static_cast<double>(std::max<long long>(0, workDuration.count()));
    if (!hasWorkSample_) {
        emaWorkNs_ = workNs;
        hasWorkSample_ = true;
    } else {
        emaWorkNs_ = emaWorkNs_ * 0.8 + workNs * 0.2;
    }

    const double budgetNs = static_cast<double>(useVSync ? screenInterval.count() : sampleInterval.count());
    if (workNs >= budgetNs * 0.85) {
        if (consecutiveSlowSteps_ < 1000) {
            ++consecutiveSlowSteps_;
        }
    } else {
        consecutiveSlowSteps_ = 0;
    }
}

unsigned FPSSync::advanceFramesAt(TimePoint now) {
    if (useVSync) return advanceVSyncFrames(now);

    if (lastFrame == MIN_TIME) {
        start(now);
    }

    if (now - lastFrame > RESYNC_AFTER) {
        // Far behind: a pause or the app in the background, not a stall. Start counting again from now.
        lastFrame = now;
    }

    if (isOverloaded()) {
        // Sustained core overload: never run multi-frame catch-up batches (which amplify 22ms frames
        // into 44/66/88ms freezes). Re-anchor one frame ahead of now so wait() still paces normal
        // frames at contentRefreshRate (e.g. 60 Hz on a 90/120 Hz screen) instead of latching at 0ms.
        if (now > lastFrame) {
            lastFrame = now + sampleInterval;
        } else {
            lastFrame = lastFrame + sampleInterval;
        }
        return 1;
    }

    long long frames = std::clamp<long long>((now - lastFrame) / sampleInterval, 1, MAX_CATCH_UP_FRAMES);
    lastFrame = lastFrame + sampleInterval * frames;

    return static_cast<unsigned>(frames);
}

// With vsync the game runs one frame per screen refresh. Lightweight cores recover brief OS stalls
// up to MAX_CATCH_UP_FRAMES (2); overloaded cores slow down smoothly at 1 frame/step instead of spiraling.
unsigned FPSSync::advanceVSyncFrames(TimePoint now) {
    if (windowStart == MIN_TIME) {
        windowStart = now;
        windowFrames = 0;
    } else if (++windowFrames >= MEASURE_FRAMES) {
        double seconds = std::chrono::duration<double>(now - windowStart).count();
        double measuredRate = seconds > 0 ? windowFrames / seconds : 0;
        windowStart = now;
        windowFrames = 0;
        if (measuredRate > screenRefreshRate * TOO_FAST_RATIO) {
            LOGI("Screen refreshes at %f Hz, not %f: timing the game by the clock", measuredRate, screenRefreshRate);
            useVSync = false;
            lastFrame = MIN_TIME;
            measuredScreenRate = measuredRate;
            return 1;
        }
    }

    if (nextVSync == MIN_TIME || now - nextVSync > RESYNC_AFTER || nextVSync - now > RESYNC_AFTER) {
        nextVSync = now + screenInterval;
        return 1;
    }

    if (isOverloaded()) {
        nextVSync = now + screenInterval;
        return 1;
    }

    long long frames = 1;
    if (now > nextVSync) {
        frames = std::min<long long>(1 + (now - nextVSync) / screenInterval, MAX_CATCH_UP_FRAMES);
    }
    nextVSync = nextVSync + screenInterval * frames;
    return static_cast<unsigned>(frames);
}

FPSSync::FPSSync(double contentRefreshRate, double screenRefreshRate) {
    this->contentRefreshRate = contentRefreshRate;
    this->screenRefreshRate = screenRefreshRate;
    // Game Boy, Game Boy Color and GBA games run at their own 59.73 fps, timed by the clock, not at the screen's rate:
    // run at a 60 Hz screen's rate they played everything about 0.5% fast and sharp (more on a screen a little over
    // 60 Hz), a pitch difference heard next to Pizza Boy, which plays them at the console's own pitch. The price is
    // one frame shown twice every few seconds, which these games hide well. Other systems keep vsync.
    const bool handheldTiming = std::abs(contentRefreshRate - HANDHELD_REFRESH_RATE) < 0.01;
    this->useVSync = !handheldTiming && std::abs(contentRefreshRate - screenRefreshRate) < FPS_TOLERANCE;
    this->sampleInterval = Duration(std::llround(1e9 / contentRefreshRate));
    this->screenInterval = Duration(std::llround(1e9 / screenRefreshRate));
    reset();
}

void FPSSync::start(TimePoint now) {
    LOGI("Starting game with fps %f on a screen with refresh rate %f. Using vsync: %d", contentRefreshRate, screenRefreshRate, useVSync);
    lastFrame = now;
}

void FPSSync::reset() {
    lastFrame = MIN_TIME;
    nextVSync = MIN_TIME;
    windowStart = MIN_TIME;
    windowFrames = 0;
    emaWorkNs_ = 0.0;
    hasWorkSample_ = false;
    consecutiveSlowSteps_ = 0;
}

// With vsync the core runs at the screen's rate, not its own: a GBA game (59.73 fps) on a 60 Hz screen makes
// 0.45% more sound per second than its nominal sample rate. The audio has to expect that, or the buffer drifts and
// the speed correction has to work against it all the time (it was the other way round, a 0.9% error).
double FPSSync::getTimeStretchFactor() {
    return useVSync ? screenRefreshRate / contentRefreshRate : 1.0;
}

double FPSSync::consumeMeasuredScreenRate() {
    double rate = measuredScreenRate;
    measuredScreenRate = 0;
    return rate;
}

void FPSSync::wait() {
    if (useVSync) return;
    std::this_thread::sleep_until(lastFrame);
}

} //namespace libretrodroid
