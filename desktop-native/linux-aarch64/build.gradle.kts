plugins {
    id("merman.desktop-native-publish")
}

mermanDesktopNative {
    nativeTarget.set("linux-aarch64")
    nativeFileName.set("libmerman_ffi.so")
    artifactId.set("merman-native-linux-aarch64")
    supportedHostOs.set(setOf("darwin", "linux"))
}
