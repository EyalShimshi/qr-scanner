# R8 shrinks and obfuscates release builds. Libraries bring their own keep rules (zxing-cpp keeps
# zxingcpp.**, which its native code reaches by name; kotlinx.serialization keeps its serializers).
# Write new rules with the constructor when code creates the class by reflection:
# -keep class A { <init>(); }  (gradle.properties keeps AGP 8's looser meaning for older libraries).

# Line numbers for crash reports. Class and method names are decoded with the build's
# mapping-N.zip from its release (MAINTAINING.md, "Crash reports").
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
