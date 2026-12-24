# Compose, coroutines and the AndroidX libraries ship their own rules.

# Read by name in ui/components/ScreenReaders.kt (DECISIONS 428): Compose's list of the accessibility services that are on.
-keepclassmembers class androidx.compose.ui.platform.AndroidComposeView {
    androidx.compose.ui.platform.AndroidComposeViewAccessibilityDelegateCompat composeAccessibilityDelegate;
}
-keepclassmembers class androidx.compose.ui.platform.AndroidComposeViewAccessibilityDelegateCompat {
    java.util.List _enabledServices;
}
