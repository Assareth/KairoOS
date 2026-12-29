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

#include "imagerendereres2.h"
#include "../../libretro-common/include/libretro.h"
#include <cstring>

namespace libretrodroid {

ImageRendererES2::ImageRendererES2()
    : ownerContext_(eglGetCurrentContext()) {
    glGenTextures(1, &currentTexture);
    glBindTexture(GL_TEXTURE_2D, currentTexture);
}

ImageRendererES2::~ImageRendererES2() {
    const EGLContext current = eglGetCurrentContext();
    if (current != EGL_NO_CONTEXT && current == ownerContext_ && currentTexture != 0) {
        glDeleteTextures(1, &currentTexture);
        currentTexture = 0;
    }
}

void ImageRendererES2::onNewFrame(const void *data, unsigned width, unsigned height, size_t pitch) {
    glBindTexture(GL_TEXTURE_2D, currentTexture);

    glPixelStorei(GL_UNPACK_ALIGNMENT, bytesPerPixel);

    const void* uploadData = data;
    if (pixelFormat == RETRO_PIXEL_FORMAT_XRGB8888) {
        uploadData = convertDataFromRGB8888(data, pitch * height);
    } else if (pixelFormat == RETRO_PIXEL_FORMAT_0RGB1555) {
        uploadData = convertDataFrom0RGB1555(data, width, height, pitch);
    }

    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, linear ? GL_LINEAR : GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, linear ? GL_LINEAR : GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

    if (lastFrameSize.first != width || lastFrameSize.second != height) {
        glTexImage2D(GL_TEXTURE_2D, 0, glInternalFormat, width, height, 0, glFormat, glType, nullptr);
    }

    // If the given texture has the correct size we just upload it.
    if (bytesPerPixel * width == pitch) {
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, width, height, glFormat, glType, uploadData);
    } else {
        // Here we are forced to take the long and slow way to upload the padded texture.
        for (unsigned int i = 0; i < height; i++) {
            auto row = static_cast<const char*>(uploadData) + (pitch) * i;
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, i, width, 1, glFormat, glType, row);
        }
    }

    glBindTexture(GL_TEXTURE_2D, 0);

    Renderer::onNewFrame(data, width, height, pitch);
}

const void* ImageRendererES2::convertDataFromRGB8888(const void *data, size_t size) {
    if (data == nullptr || size < 4) {
        return data;
    }
    if (conversionScratch_.size() < size) {
        conversionScratch_.resize(size);
    }
    const auto* src = static_cast<const uint8_t*>(data);
    uint8_t* dst = conversionScratch_.data();

    size_t i = 0;
    for (; i + 3 < size; i += 4) {
        dst[i + 0] = src[i + 2];
        dst[i + 1] = src[i + 1];
        dst[i + 2] = src[i + 0];
        dst[i + 3] = src[i + 3];
    }
    if (i < size) {
        std::memcpy(dst + i, src + i, size - i);
    }
    return dst;
}

uintptr_t ImageRendererES2::getTexture() {
    return currentTexture;
}

uintptr_t ImageRendererES2::getFramebuffer() {
    return 0; // ImageRender does not really expose a framebuffer.
}

void ImageRendererES2::setPixelFormat(int pixelFormat) {
    this->pixelFormat = pixelFormat;

    switch (pixelFormat) {
        case RETRO_PIXEL_FORMAT_XRGB8888:
            this->glInternalFormat = GL_RGBA;
            this->glFormat = GL_RGBA;
            this->glType = GL_UNSIGNED_BYTE;
            this->bytesPerPixel = 4;
            break;

        default:
        case RETRO_PIXEL_FORMAT_0RGB1555:
        case RETRO_PIXEL_FORMAT_RGB565:
            this->glInternalFormat = GL_RGB;
            this->glFormat = GL_RGB;
            this->glType = GL_UNSIGNED_SHORT_5_6_5;
            this->bytesPerPixel = 2;
            break;
    }
}

const void* ImageRendererES2::convertDataFrom0RGB1555(const void *data, unsigned int width, unsigned int height, size_t pitch) {
    (void)width;
    const size_t totalBytes = pitch * height;
    if (data == nullptr || totalBytes < 2 || bytesPerPixel == 0) {
        return data;
    }
    if (conversionScratch_.size() < totalBytes) {
        conversionScratch_.resize(totalBytes);
    }
    const auto* src = static_cast<const uint16_t*>(data);
    auto* dst = reinterpret_cast<uint16_t*>(conversionScratch_.data());
    const size_t count = totalBytes / bytesPerPixel;

    for (size_t i = 0; i < count; ++i) {
        const uint16_t px = src[i];
        dst[i] = static_cast<uint16_t>(
            ((0x1Fu) & px)
            | (((0x1Fu << 5) & px) << 1)
            | (((0x1Fu << 10) & px) << 1)
        );
    }
    return dst;
}

void ImageRendererES2::updateRenderedResolution(unsigned int width, unsigned int height) {}

bool ImageRendererES2::rendersInVideoCallback() {
    return false;
}

void ImageRendererES2::setShaders(ShaderManager::Chain shaders) {
    this->linear = shaders.linearTexture;
}

// ES2 Renderer doesn't currently support multiple passes.
Renderer::PassData ImageRendererES2::getPassData(unsigned int layer) {
    return { };
}

} //namespace libretrodroid
