/*
 *     Copyright (C) 2021  Filippo Scognamiglio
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

#include "vfs.h"

#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <optional>
#include <strings.h>
#include <sys/stat.h>
#include <unistd.h>

#include <vfs/vfs_implementation.h>
#include "../log.h"
#include "../utils/utils.h"

namespace libretrodroid {

namespace {
// Matches RFILE_HINT_UNBUFFERED in libretro-common/vfs/vfs_implementation.c.
constexpr unsigned int kRfileHintUnbuffered = (1u << 8);
} // namespace

const char *VFS::path(struct retro_vfs_file_handle* stream) {
    LOGV("VFS Calling path");
    return retro_vfs_file_get_path_impl(stream);
}

struct retro_vfs_file_handle* VFS::open(const char* path, unsigned int mode, unsigned int hints) {
    LOGV("VFS Calling open: %s %i", path, mode);
    auto result = VFS::getInstance().virtualOpen(path, mode, hints);
    if (result != nullptr) {
        return result;
    }

    return retro_vfs_file_open_impl(path, mode, hints);
}

int VFS::close(struct retro_vfs_file_handle *stream) {
    LOGV("VFS Calling close");
    if (stream == nullptr) {
        return -1;
    }

    bool isVirtual = false;
    {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        isVirtual = instance.virtualOffsets_.erase(stream) > 0;
    }

    if (isVirtual) {
        // Virtual handles own stream->fd exclusively (stream->fp is always nullptr) and are
        // allocated with calloc(), so close fd exactly once and free with free().
        if (stream->fd >= 0) {
            ::close(stream->fd);
            stream->fd = -1;
        }
        if (stream->buf) {
            free(stream->buf);
            stream->buf = nullptr;
        }
        if (stream->orig_path) {
            free(stream->orig_path);
            stream->orig_path = nullptr;
        }
        free(stream);
        return 0;
    }

    return retro_vfs_file_close_impl(stream);
}

int64_t VFS::size(struct retro_vfs_file_handle *stream) {
    LOGV("VFS Calling size");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        if (instance.virtualOffsets_.find(stream) != instance.virtualOffsets_.end()) {
            return stream->size;
        }
    }
    return retro_vfs_file_size_impl(stream);
}

int64_t VFS::tell(struct retro_vfs_file_handle *stream) {
    LOGV("VFS Calling tell");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        auto it = instance.virtualOffsets_.find(stream);
        if (it != instance.virtualOffsets_.end()) {
            return it->second;
        }
    }
    return retro_vfs_file_tell_impl(stream);
}

int64_t VFS::seek(struct retro_vfs_file_handle *stream, int64_t offset, int seek_position) {
    LOGV("VFS Calling seek");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        auto it = instance.virtualOffsets_.find(stream);
        if (it != instance.virtualOffsets_.end()) {
            int64_t base = 0;
            switch (seek_position) {
                case RETRO_VFS_SEEK_POSITION_START:
                    base = 0;
                    break;
                case RETRO_VFS_SEEK_POSITION_CURRENT:
                    base = it->second;
                    break;
                case RETRO_VFS_SEEK_POSITION_END:
                    base = static_cast<int64_t>(stream->size);
                    break;
                default:
                    return -1;
            }
            const int64_t target = base + offset;
            if (target < 0) {
                return -1;
            }
            it->second = target;
            // Match libretro-common/vfs_implementation.c (and fseeko/rfseek callers such as
            // Azahar FileUtil::GetSize/IOFile::Seek): return 0 on success and -1 on error,
            // NOT the new byte offset (callers query tell() for the position).
            return 0;
        }
    }
    return retro_vfs_file_seek_impl(stream, offset, seek_position);
}

int64_t VFS::read(struct retro_vfs_file_handle *stream, void *s, uint64_t len) {
    LOGV("VFS Calling read");
    if (stream != nullptr) {
        int fd = -1;
        int64_t offset = 0;
        bool isVirtual = false;
        {
            auto& instance = VFS::getInstance();
            std::lock_guard<std::mutex> lock(instance.virtualMutex_);
            auto it = instance.virtualOffsets_.find(stream);
            if (it != instance.virtualOffsets_.end()) {
                isVirtual = true;
                fd = stream->fd;
                offset = it->second;
            }
        }
        if (isVirtual) {
            if (s == nullptr || fd < 0) {
                return -1;
            }
            uint8_t* dst = static_cast<uint8_t*>(s);
            uint64_t totalRead = 0;
            while (totalRead < len) {
                const ssize_t readNow = pread64(
                    fd,
                    dst + totalRead,
                    static_cast<size_t>(len - totalRead),
                    static_cast<off64_t>(offset + static_cast<int64_t>(totalRead))
                );
                if (readNow < 0) {
                    if (errno == EINTR) {
                        continue;
                    }
                    return totalRead > 0 ? static_cast<int64_t>(totalRead) : -1;
                }
                if (readNow == 0) {
                    break;
                }
                totalRead += static_cast<uint64_t>(readNow);
            }
            {
                auto& instance = VFS::getInstance();
                std::lock_guard<std::mutex> lock(instance.virtualMutex_);
                auto it = instance.virtualOffsets_.find(stream);
                if (it != instance.virtualOffsets_.end()) {
                    it->second = offset + static_cast<int64_t>(totalRead);
                }
            }
            return static_cast<int64_t>(totalRead);
        }
    }
    return retro_vfs_file_read_impl(stream, s, len);
}

int64_t VFS::write(struct retro_vfs_file_handle *stream, const void *s, uint64_t len) {
    LOGV("VFS Calling write");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        if (instance.virtualOffsets_.find(stream) != instance.virtualOffsets_.end()) {
            return -1;
        }
    }
    return retro_vfs_file_write_impl(stream, s, len);
}

int VFS::flush(struct retro_vfs_file_handle *stream) {
    LOGV("VFS Calling flush");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        if (instance.virtualOffsets_.find(stream) != instance.virtualOffsets_.end()) {
            return 0;
        }
    }
    return retro_vfs_file_flush_impl(stream);
}

int VFS::remove(const char *path) {
    LOGV("VFS Calling remove");
    return retro_vfs_file_remove_impl(path);
}

int VFS::rename(const char *old_path, const char *new_path) {
    LOGV("VFS Calling rename");
    return retro_vfs_file_rename_impl(old_path, new_path);
}

int64_t VFS::truncate(struct retro_vfs_file_handle* stream, int64_t length) {
    LOGV("VFS Calling truncate");
    if (stream != nullptr) {
        auto& instance = VFS::getInstance();
        std::lock_guard<std::mutex> lock(instance.virtualMutex_);
        if (instance.virtualOffsets_.find(stream) != instance.virtualOffsets_.end()) {
            return -1;
        }
    }
    return retro_vfs_file_truncate_impl(stream, length);
}

retro_vfs_interface * VFS::getInterface() {
    return new retro_vfs_interface {
        /* Introduced in VFS API v1 */
        &VFS::path,
        &VFS::open,
        &VFS::close,
        &VFS::size,
        &VFS::tell,
        &VFS::seek,
        &VFS::read,
        &VFS::write,
        &VFS::flush,
        &VFS::remove,
        &VFS::rename,

        /* Introduced in VFS API v2 */
        &VFS::truncate
    };
}

void VFS::initialize(std::vector<VFSFile> files) {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    this->virtualFiles = std::move(files);
}

void VFS::deinitialize() {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    virtualFiles.clear();
}

int VFS::openDuplicateFD(const char *path) {
    if (path == nullptr) {
        return -1;
    }
    std::lock_guard<std::mutex> lock(virtualMutex_);
    VFSFile* virtualFile = findVirtualFile(path);
    if (virtualFile == nullptr) {
        return -1;
    }
    int dupFd = dup(virtualFile->getFD());
    if (dupFd >= 0) {
        lseek64(dupFd, 0, SEEK_SET);
    }
    return dupFd;
}

void VFS::resetAllOffsets() {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    for (auto& virtualFile : virtualFiles) {
        lseek64(virtualFile.getFD(), 0, SEEK_SET);
    }
}

size_t VFS::getVirtualFileCount() const {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    return virtualFiles.size();
}

std::string VFS::getVirtualFilePath(size_t index) const {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    if (index >= virtualFiles.size()) {
        return {};
    }
    return virtualFiles[index].getFileName();
}

int VFS::getVirtualFileFD(size_t index) const {
    std::lock_guard<std::mutex> lock(virtualMutex_);
    if (index >= virtualFiles.size()) {
        return -1;
    }
    return virtualFiles[index].getFD();
}

struct retro_vfs_file_handle* VFS::virtualOpen(const char *path, unsigned int mode, unsigned int hints) {
    LOGV("VFS Calling open: %s %i", path, mode);

    std::lock_guard<std::mutex> lock(virtualMutex_);
    VFSFile* virtualFile = findVirtualFile(path);

    if (virtualFile == nullptr) {
        return nullptr;
    }

    LOGD("VFS Performing virtual file open: %s", virtualFile->getFileName().data());

    const int duplicateFD = dup(virtualFile->getFD());
    if (duplicateFD < 0) {
        LOGE("VFS dup() failed for %s: %s", virtualFile->getFileName().data(), strerror(errno));
        return nullptr;
    }

    int64_t fileSize = -1;
    struct stat64 st {};
    if (fstat64(duplicateFD, &st) == 0 && S_ISREG(st.st_mode)) {
        fileSize = static_cast<int64_t>(st.st_size);
    } else {
        fileSize = lseek64(duplicateFD, 0, SEEK_END);
    }
    if (fileSize < 0) {
        LOGE("VFS failed to determine size for %s: %s", virtualFile->getFileName().data(), strerror(errno));
        ::close(duplicateFD);
        return nullptr;
    }

    auto* stream = static_cast<struct retro_vfs_file_handle*>(
        calloc(1, sizeof(struct retro_vfs_file_handle))
    );
    if (stream == nullptr) {
        ::close(duplicateFD);
        return nullptr;
    }

    LOGV("VFS Virtual file size: %lld", static_cast<long long>(fileSize));

    // Own duplicateFD directly without fdopen() to prevent fdsan/double-close violations, and
    // track logical offset per handle in virtualOffsets_ using pread64().
    stream->fd = duplicateFD;
    stream->hints = hints | kRfileHintUnbuffered;
    stream->size = static_cast<uint64_t>(fileSize);
    stream->buf = nullptr;
    stream->fp = nullptr;
    stream->orig_path = strdup(virtualFile->getFileName().data());
    stream->mappos = 0;
    stream->mapsize = 0;
    stream->mapped = nullptr;
    stream->scheme = VFS_SCHEME_NONE;

    virtualOffsets_[stream] = 0;
    return stream;
}

static const char* extractBasename(const char* path) {
    if (path == nullptr) {
        return "";
    }
    const char* slash = strrchr(path, '/');
    const char* backslash = strrchr(path, '\\');
    const char* lastSep = slash > backslash ? slash : backslash;
    return lastSep != nullptr ? (lastSep + 1) : path;
}

VFSFile* VFS::findVirtualFile(const char *path) {
    if (path == nullptr) {
        return nullptr;
    }
    for (auto& virtualFile : virtualFiles) {
        if (strcmp(path, virtualFile.getFileName().data()) == 0) {
            return &virtualFile;
        }
    }
    const char* requestedBase = extractBasename(path);
    if (requestedBase[0] != '\0') {
        for (auto& virtualFile : virtualFiles) {
            const char* candidateBase = extractBasename(virtualFile.getFileName().data());
            if (strcasecmp(requestedBase, candidateBase) == 0) {
                return &virtualFile;
            }
        }
    }
    return nullptr;
}

} // namespace libretrodroid