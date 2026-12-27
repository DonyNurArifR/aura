cmake_minimum_required(VERSION 3.22)
project(aura_web CXX)

# Built for the live flavor only (it passes -DAURA_WEB=ON). The demo flavor has no network code at all.
if(NOT AURA_WEB)
  return()
endif()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# marauders' C ABI: the header from the pinned submodule, and the library built by scripts/build-web-lib.sh.
set(MARAUDERS_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/marauders-scrape/crates/marauders-ffi)
set(MARAUDERS_LIB ${CMAKE_CURRENT_SOURCE_DIR}/../../live/jniLibs/${ANDROID_ABI}/libmarauders_ffi.so)
if(NOT EXISTS ${MARAUDERS_LIB})
  message(FATAL_ERROR "libmarauders_ffi.so is missing for ${ANDROID_ABI}. Run scripts/build-web-lib.sh.")
endif()
add_library(marauders_ffi SHARED IMPORTED)
set_target_properties(marauders_ffi PROPERTIES IMPORTED_LOCATION ${MARAUDERS_LIB})

add_library(aura_web SHARED aura_web.cpp jni_glue.cpp)
target_include_directories(aura_web PRIVATE ${MARAUDERS_DIR}/include)
target_link_libraries(aura_web PRIVATE marauders_ffi)
# Pages of 16 KB, as Android 15 and Google Play require.
target_link_options(aura_web PRIVATE -Wl,-z,max-page-size=16384)
