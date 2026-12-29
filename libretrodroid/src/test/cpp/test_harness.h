#ifndef LIBRETRODROID_TEST_HARNESS_H
#define LIBRETRODROID_TEST_HARNESS_H

#include <cmath>
#include <cstdio>
#include <functional>
#include <string>
#include <vector>

namespace kairo_test {

struct TestCase {
    std::string name;
    std::function<void()> fn;
};

inline std::vector<TestCase>& registry() {
    static std::vector<TestCase> cases;
    return cases;
}

inline int& failures() {
    static int count = 0;
    return count;
}

inline int& currentFailures() {
    static int count = 0;
    return count;
}

struct Registrar {
    Registrar(const char* name, std::function<void()> fn) {
        registry().push_back(TestCase{name, std::move(fn)});
    }
};

inline int runAll() {
    int passed = 0;
    int failed = 0;
    for (const auto& tc : registry()) {
        currentFailures() = 0;
        tc.fn();
        if (currentFailures() == 0) {
            std::printf("[PASS] %s\n", tc.name.c_str());
            ++passed;
        } else {
            std::printf("[FAIL] %s (%d assertions failed)\n", tc.name.c_str(), currentFailures());
            ++failed;
        }
    }
    std::printf("Summary: %d passed, %d failed\n", passed, failed);
    return failed == 0 ? 0 : 1;
}

} // namespace kairo_test

#define KAIRO_TEST(name)                                                                           \
    static void test_fn_##name();                                                                  \
    static ::kairo_test::Registrar reg_##name(#name, test_fn_##name);                              \
    static void test_fn_##name()

#define ASSERT_TRUE(cond)                                                                          \
    do {                                                                                           \
        if (!(cond)) {                                                                             \
            std::fprintf(stderr, "  ASSERT_TRUE failed at %s:%d: %s\n", __FILE__, __LINE__, #cond);\
            ++::kairo_test::currentFailures();                                                     \
            ++::kairo_test::failures();                                                            \
        }                                                                                          \
    } while (0)

#define ASSERT_FALSE(cond) ASSERT_TRUE(!(cond))

#define ASSERT_EQ(expected, actual)                                                                \
    do {                                                                                           \
        const auto& _e = (expected);                                                               \
        const auto& _a = (actual);                                                                 \
        if (!(_e == _a)) {                                                                         \
            std::fprintf(stderr, "  ASSERT_EQ failed at %s:%d: %s != %s\n", __FILE__, __LINE__,    \
                         #expected, #actual);                                                      \
            ++::kairo_test::currentFailures();                                                     \
            ++::kairo_test::failures();                                                            \
        }                                                                                          \
    } while (0)

#define ASSERT_NEAR(expected, actual, tol)                                                         \
    do {                                                                                           \
        double _e = static_cast<double>(expected);                                                 \
        double _a = static_cast<double>(actual);                                                   \
        if (std::fabs(_e - _a) > static_cast<double>(tol)) {                                       \
            std::fprintf(stderr,                                                                   \
                         "  ASSERT_NEAR failed at %s:%d: expected %.6f, got %.6f (tol %.6f)\n",    \
                         __FILE__, __LINE__, _e, _a, static_cast<double>(tol));                    \
            ++::kairo_test::currentFailures();                                                     \
            ++::kairo_test::failures();                                                            \
        }                                                                                          \
    } while (0)

#endif // LIBRETRODROID_TEST_HARNESS_H
