cmake_minimum_required(VERSION 3.22.1)
project(telefam_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Strip symbols and enable stack protector / fortify in release
set(CMAKE_CXX_FLAGS_RELEASE "${CMAKE_CXX_FLAGS_RELEASE} -O2 -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2")

set(SHARED_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../shared/cpp")

add_library(telefam_core SHARED
    "${SHARED_CPP_DIR}/telefam_core.cpp"
    "telefam_jni.cpp"
)

target_include_directories(telefam_core PRIVATE
    "${SHARED_CPP_DIR}"
)

find_library(log-lib log)
target_link_libraries(telefam_core ${log-lib})
