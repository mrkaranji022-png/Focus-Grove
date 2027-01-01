# Building Focus Grove

Requires JDK 17 and Android SDK platform 34 / build-tools 34.0.0.
No Gradle and no external libraries: aapt2 compiles resources, javac compiles
the Java sources, d8 dexes, zipalign aligns, apksigner signs.

Signing: use your own release keystore for any public build and keep it
backed up safely. Never commit a keystore or its password to this repo.
Launcher icons are PNGs under res/mipmap-* in the original project; add your
own icon PNGs there before building (adaptive icon XML is included).
