plugins {
    id("merman.desktop-native-publish")
}

mermanDesktopNative {
    nativeTarget.set("darwin-x86-64")
    nativeFileName.set("libmerman_ffi.dylib")
    artifactId.set("merman-native-darwin-x86-64")
    supportedHostOs.set(setOf("darwin"))
}
