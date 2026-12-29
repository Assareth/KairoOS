cmake_minimum_required(VERSION 3.13.2)
project(libretrodroid_host_tests LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -Wall -Wextra -Wno-unused-function")

set(CPP_SRC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../main/cpp")

include_directories("${CPP_SRC_DIR}")

add_executable(libretrodroid_core_tests
    test_core_logic.cpp
    "${CPP_SRC_DIR}/videolayout.cpp"
    "${CPP_SRC_DIR}/utils/rect.cpp"
)

enable_testing()
add_test(NAME libretrodroid_core_tests COMMAND libretrodroid_core_tests)
