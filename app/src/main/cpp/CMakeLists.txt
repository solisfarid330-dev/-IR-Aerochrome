cmake_minimum_required(VERSION 3.22.1)
project(iraerochrome LANGUAGES C CXX)

include(FetchContent)
FetchContent_Declare(
    libraw
    GIT_REPOSITORY https://github.com/LibRaw/LibRaw.git
    GIT_TAG 0.21.3
    GIT_SHALLOW TRUE
)
FetchContent_GetProperties(libraw)
if(NOT libraw_POPULATED)
    FetchContent_Populate(libraw)
endif()

set(LIBRAW_ROOT "${libraw_SOURCE_DIR}")
file(GLOB_RECURSE LIBRAW_SOURCES CONFIGURE_DEPENDS "${LIBRAW_ROOT}/src/*.cpp")
# Exclude optional Phase One translation units not used in LibRaw's standard library build.
list(FILTER LIBRAW_SOURCES EXCLUDE REGEX "/(preprocessing|postprocessing)/[^/]*_ph\\.cpp$")

add_library(libraw_static STATIC ${LIBRAW_SOURCES})
target_include_directories(libraw_static PUBLIC
    "${LIBRAW_ROOT}"
    "${LIBRAW_ROOT}/libraw"
    "${LIBRAW_ROOT}/internal"
)
target_compile_definitions(libraw_static PRIVATE
    NODEPS
    LIBRAW_NOTHREADS
    LIBRAW_NO_IOSTREAMS_DATASTREAM
)
set_target_properties(libraw_static PROPERTIES
    POSITION_INDEPENDENT_CODE ON
    CXX_STANDARD 17
    CXX_STANDARD_REQUIRED ON
)

add_library(iraerochrome SHARED libraw_jni.cpp)
target_include_directories(iraerochrome PRIVATE "${LIBRAW_ROOT}")
target_compile_features(iraerochrome PRIVATE cxx_std_17)
target_link_libraries(iraerochrome PRIVATE libraw_static jnigraphics android log)
