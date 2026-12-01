# Project specific R8 rules.
#
# R8 full mode (the AGP default) does not keep the no-argument constructor of a kept class unless a rule asks
# for it. ML Kit creates its component registrars by reflection from the manifest, so without this rule the
# optimized app cannot start ML Kit and every text reading fails (bug of v0.2.0).
# scripts/check-reflection-constructors.sh verifies the final APK in CI.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
