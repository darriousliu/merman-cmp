plugins {
    id("merman.desktop-native-publish")
}

mermanDesktopNative {
    nativeTarget.set("linux-x86-64")
    nativeFileName.set("libmerman_ffi.so")
    artifactId.set("merman-native-linux-x86-64")
    supportedHostOs.set(setOf("darwin", "linux"))
}
