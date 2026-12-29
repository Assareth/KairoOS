cmake_minimum_required(VERSION 3.13.2)
project(libretrodroid_host_tests LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -Wall -Wextra -Wno-unused-function")

set(CPP_SRC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../main/cpp")

include_directories(
    "${CPP_SRC_DIR}/libretro/libretro-common/include"
    "${CPP_SRC_DIR}"
)

add_definitions(-DVFS_FRONTEND -DHAVE_STRL)

add_executable(libretrodroid_core_tests
    test_core_logic.cpp
    "${CPP_SRC_DIR}/videolayout.cpp"
    "${CPP_SRC_DIR}/input.cpp"
    "${CPP_SRC_DIR}/fpssync.cpp"
    "${CPP_SRC_DIR}/utils/rect.cpp"
    "${CPP_SRC_DIR}/utils/utils.cpp"
    "${CPP_SRC_DIR}/vfs/vfs.cpp"
    "${CPP_SRC_DIR}/vfs/vfsfile.cpp"
    "${CPP_SRC_DIR}/vfs/fdwrapper.cpp"
    "${CPP_SRC_DIR}/libretro/libretro-common/vfs/vfs_implementation.c"
    "${CPP_SRC_DIR}/libretro/libretro-common/string/stdstring.c"
    "${CPP_SRC_DIR}/libretro/libretro-common/encodings/encoding_utf.c"
    "${CPP_SRC_DIR}/libretro/libretro-common/file/file_path.c"
    "${CPP_SRC_DIR}/libretro/libretro-common/time/rtime.c"
)

enable_testing()
add_test(NAME libretrodroid_core_tests COMMAND libretrodroid_core_tests)
