plugins {
    id("merman.desktop-native-publish")
}

mermanDesktopNative {
    nativeTarget.set("windows-x86-64")
    nativeFileName.set("merman_ffi.dll")
    artifactId.set("merman-native-windows-x86-64")
    supportedHostOs.set(setOf("windows"))
}
