`bash build.sh /absolute/path/libsurface_plugin_location.dylib` builds the v1
ABI on macOS 11+; optionally set `SURFACE_MACOS_ARCH`.

`current` explicitly fails until the host supports asynchronous CoreLocation
authorization and delegate callbacks. No cached or invented location is returned.
