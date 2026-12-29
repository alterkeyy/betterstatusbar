# ============================================================
# LSPosed module ProGuard rules
# ============================================================

# The hook class is referenced by name in META-INF/xposed/java_init.list.
# LSPosed finds it via Class.forName() at runtime, so its name
# must never be obfuscated or removed.
-keep class dev.module.betterstatusbar.BrightnessGestureHook { *; }

# Keep ModuleStatusChecker as it is hooked by the module and called by the app.
-keep class dev.module.betterstatusbar.ModuleStatusChecker { *; }

# AAPT keeps manifest components. Only our pages need constructor lookup on restore.
-keep public class dev.module.betterstatusbar.* extends androidx.fragment.app.Fragment {
    public <init>();
}

# LibXposed API is compileOnly and supplied by the framework at runtime.
# Its API-version annotations are not needed in the APK.
-dontwarn io.github.libxposed.annotation.**

# Resource adaptation
-adaptresourcefilecontents META-INF/xposed/java_init.list

# BrightnessInfo is accessed via Display.getBrightnessInfo() — keep its fields.
-keep class android.hardware.display.BrightnessInfo { *; }

# Naming and Obfuscation
# Enabling obfuscation can significantly reduce size. 
# We keep the entry points above.
