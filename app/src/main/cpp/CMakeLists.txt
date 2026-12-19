# Set the minimum version of CMake that can be used
cmake_minimum_required(VERSION 3.10)

# Set the project name
project(DPITunnel-cli)

include(ExternalProject)

# OpenSSL 3.5 is the current LTS branch (supported until April 2030)
set(OPENSSL_VERSION "3.5.10")
set(OPENSSL_SHA256 "809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03")
# Install outside the jniLibs output directory so nothing from OpenSSL ends up in the APK
set(OPENSSL_PREFIX ${CMAKE_BINARY_DIR}/openssl)

# OpenSSL's Android target looks for the NDK clang on PATH
get_filename_component(NDK_TOOLCHAIN_BIN ${CMAKE_C_COMPILER} DIRECTORY)
set(OPENSSL_ENV ${CMAKE_COMMAND} -E env
        PATH=${NDK_TOOLCHAIN_BIN}:$ENV{PATH}
        ANDROID_NDK_ROOT=${ANDROID_NDK}
        ANDROID_NDK_HOME=${ANDROID_NDK})

cmake_host_system_information(RESULT HOST_CORES QUERY NUMBER_OF_LOGICAL_CORES)

# Add OpenSSL as external project
ExternalProject_Add(OpenSSL
        URL https://github.com/openssl/openssl/releases/download/openssl-${OPENSSL_VERSION}/openssl-${OPENSSL_VERSION}.tar.gz
        URL_HASH SHA256=${OPENSSL_SHA256}
        CONFIGURE_COMMAND ${OPENSSL_ENV} CC=${CMAKE_C_COMPILER} perl <SOURCE_DIR>/Configure android-${ANDROID_ARCH_NAME}
            no-shared no-module no-tests no-docs no-apps -D__ANDROID_API__=${ANDROID_NATIVE_API_LEVEL}
            --openssldir=${OPENSSL_PREFIX} --libdir=lib --prefix=${OPENSSL_PREFIX}
        UPDATE_COMMAND ""
        BUILD_COMMAND ${OPENSSL_ENV} make -j${HOST_CORES}
        INSTALL_COMMAND ${OPENSSL_ENV} make install_sw
        BUILD_BYPRODUCTS ${OPENSSL_PREFIX}/lib/libssl.a ${OPENSSL_PREFIX}/lib/libcrypto.a
        BUILD_IN_SOURCE 1
        )

file(MAKE_DIRECTORY ${OPENSSL_PREFIX}/include)
set(OPENSSL_INCLUDE_DIR ${OPENSSL_PREFIX}/include)
set(OPENSSL_SSL_LIBRARY ${OPENSSL_PREFIX}/lib/libssl.a)
set(OPENSSL_CRYPTO_LIBRARY ${OPENSSL_PREFIX}/lib/libcrypto.a)

add_library(OpenSSL::SSL STATIC IMPORTED)
add_dependencies(OpenSSL::SSL OpenSSL)
set_target_properties(OpenSSL::SSL PROPERTIES IMPORTED_LOCATION ${OPENSSL_PREFIX}/lib/libssl.a)
set_target_properties(OpenSSL::SSL PROPERTIES INTERFACE_INCLUDE_DIRECTORIES ${OPENSSL_PREFIX}/include)

add_library(OpenSSL::Crypto STATIC IMPORTED)
add_dependencies(OpenSSL::Crypto OpenSSL)
set_target_properties(OpenSSL::Crypto PROPERTIES IMPORTED_LOCATION ${OPENSSL_PREFIX}/lib/libcrypto.a)
set_target_properties(OpenSSL::Crypto PROPERTIES INTERFACE_INCLUDE_DIRECTORIES ${OPENSSL_PREFIX}/include)

set(STATIC_BINARY true)
add_subdirectory(dpitunnel-cli)

target_include_directories(DPITunnel-cli-exec
        PRIVATE
        dpitunnel-cli-android-includes
)

# Rename binary to lib<name>.so to add it in result APK
set_target_properties(
        DPITunnel-cli-exec
        PROPERTIES
        OUTPUT_NAME "libdpitunnel-cli"
        SUFFIX ".so"
)