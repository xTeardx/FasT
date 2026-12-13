# Keep Android manifest components (Activities, Services, Receivers)
-keep class com.fasttouch.app.MainActivity { *; }
-keep class com.fasttouch.app.BootReceiver { *; }
-keep class com.fasttouch.app.overlay.UnlockAndLaunchActivity { *; }
-keep class com.fasttouch.app.overlay.FastTouchAccessibilityService { *; }
-keep class com.fasttouch.app.overlay.FastTouchOverlayService { *; }
-keep class com.fasttouch.app.overlay.FastTouchTileService { *; }
