cmake_minimum_required(VERSION 3.22.1)
project(curtayn_photo LANGUAGES C CXX)
include(FetchContent)
include(ExternalProject)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
FetchContent_Declare(jpeg
    URL "${CMAKE_CURRENT_SOURCE_DIR}/vendor/libjpeg-turbo-3.1.2.tar.gz"
    URL_HASH SHA256=8f0012234b464ce50890c490f18194f913a7b1f4e6a03d6644179fa0f867d0cf)
FetchContent_GetProperties(jpeg)
if(NOT jpeg_POPULATED)
    FetchContent_Populate(jpeg)
endif()
set(JPEG_BUILD "${CMAKE_CURRENT_BINARY_DIR}/jpeg-standalone")
file(MAKE_DIRECTORY "${JPEG_BUILD}")
set(JPEG_SIMD OFF)
if(ANDROID_ABI MATCHES "arm")
    set(JPEG_SIMD ON)
endif()
ExternalProject_Add(jpeg_build SOURCE_DIR "${jpeg_SOURCE_DIR}" BINARY_DIR "${JPEG_BUILD}"
    CMAKE_ARGS -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE} -DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM} -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=android-30 -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON
        -DENABLE_SHARED=OFF -DENABLE_STATIC=ON -DWITH_TURBOJPEG=OFF -DWITH_SIMD=${JPEG_SIMD}
    BUILD_COMMAND ${CMAKE_COMMAND} --build <BINARY_DIR> --target jpeg-static --parallel 2
    INSTALL_COMMAND "" BUILD_BYPRODUCTS "${JPEG_BUILD}/libjpeg.a")
add_library(jpeg-static STATIC IMPORTED)
set_target_properties(jpeg-static PROPERTIES IMPORTED_LOCATION "${JPEG_BUILD}/libjpeg.a")
add_dependencies(jpeg-static jpeg_build)
add_library(curtayn_photo SHARED streaming_jpeg.cpp)
add_dependencies(curtayn_photo jpeg_build)
target_include_directories(curtayn_photo PRIVATE ${jpeg_SOURCE_DIR}/src ${JPEG_BUILD})
target_link_libraries(curtayn_photo PRIVATE jpeg-static jnigraphics)
target_link_options(curtayn_photo PRIVATE "-Wl,-z,max-page-size=16384")
