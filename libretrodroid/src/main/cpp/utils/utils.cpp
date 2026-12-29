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

#include <cerrno>
#include <cstring>
#include <fstream>
#include <iostream>
#include <stdexcept>
#include <sys/stat.h>
#include <unistd.h>

#include "utils.h"
#include "../log.h"

namespace libretrodroid {

namespace {
struct ScopedFd {
    int fd;
    explicit ScopedFd(int descriptor) : fd(descriptor) {}
    ~ScopedFd() {
        if (fd >= 0) {
            close(fd);
        }
    }
    ScopedFd(const ScopedFd&) = delete;
    ScopedFd& operator=(const ScopedFd&) = delete;
};
} // namespace

Utils::ReadResult Utils::readFileAsBytes(const std::string &filePath) {
    std::ifstream fileStream(filePath);
    fileStream.seekg(0, std::ios::end);
    size_t size = fileStream.tellg();
    char* bytes = new char[size];
    fileStream.seekg(0, std::ios::beg);
    fileStream.read(bytes, size);
    fileStream.close();

    return ReadResult { size, bytes };
}

Utils::ReadResult Utils::readFileAsBytes(const int fileDescriptor) {
    ScopedFd scopedFd(fileDescriptor);
    if (fileDescriptor < 0) {
        throw std::runtime_error("Cannot read from invalid file descriptor.");
    }

    int64_t fileSize = -1;
    struct stat64 st {};
    if (fstat64(fileDescriptor, &st) == 0 && S_ISREG(st.st_mode)) {
        fileSize = static_cast<int64_t>(st.st_size);
    } else {
        fileSize = lseek64(fileDescriptor, 0, SEEK_END);
        if (fileSize >= 0) {
            lseek64(fileDescriptor, 0, SEEK_SET);
        }
    }

    if (fileSize < 0) {
        throw std::runtime_error("Cannot determine file size from file descriptor.");
    }

    const size_t size = static_cast<size_t>(fileSize);
    char* bytes = size > 0 ? new char[size] : nullptr;
    size_t totalRead = 0;

    while (totalRead < size) {
        const ssize_t readNow = pread64(
            fileDescriptor,
            bytes + totalRead,
            size - totalRead,
            static_cast<off64_t>(totalRead)
        );
        if (readNow < 0) {
            if (errno == EINTR) {
                continue;
            }
            delete[] bytes;
            throw std::runtime_error("Failed while reading file descriptor.");
        }
        if (readNow == 0) {
            break;
        }
        totalRead += static_cast<size_t>(readNow);
    }

    return ReadResult { totalRead, bytes };
}

size_t Utils::getFileSize(FILE* file) {
    if (file == nullptr) {
        return 0;
    }
    fseeko(file, 0, SEEK_SET);
    fseeko(file, 0, SEEK_END);
    off_t size = ftello(file);
    fseeko(file, 0, SEEK_SET);
    return size > 0 ? static_cast<size_t>(size) : 0;
}

const char* Utils::cloneToCString(const std::string &input) {
    char* result = new char[input.length() + 1];
    std::strcpy(result, input.c_str());
    return result;
}

} //namespace libretrodroid