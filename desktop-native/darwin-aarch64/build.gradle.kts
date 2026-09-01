plugins {
    id("merman.desktop-native-publish")
}

mermanDesktopNative {
    nativeTarget.set("darwin-aarch64")
    nativeFileName.set("libmerman_ffi.dylib")
    artifactId.set("merman-native-darwin-aarch64")
    supportedHostOs.set(setOf("darwin"))
}
