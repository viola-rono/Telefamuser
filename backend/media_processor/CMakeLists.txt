cmake_minimum_required(VERSION 3.16)
project(telefam_media_cli LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(CMAKE_CXX_FLAGS_RELEASE "${CMAKE_CXX_FLAGS_RELEASE} -O2 -fstack-protector-strong -D_FORTIFY_SOURCE=2")

add_executable(telefam_media_cli
    src/main.cpp
    ../../shared/cpp/telefam_core.cpp
)

target_include_directories(telefam_media_cli PRIVATE
    ../../shared/cpp
)
