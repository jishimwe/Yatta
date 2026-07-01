---
type: design
feature: cover-resolution
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/cover-resolution
---

# Cover Resolution Upgrade — Design

Upgrades cover resolution across the library and hero interface, solving the blocky/soft cover art problem on tablets and larger devices.

## What was built

### 1. Decoupled Cover Resolution (`BitmapDownscaler.kt`)
Added a new constant `COVER_THUMB_TARGET_PX = 960` alongside the existing page-grid `THUMB_TARGET_PX = 256`. 
- **`COVER_THUMB_TARGET_PX = 960`** is sized to keep the foreground cover art in the `HeroCarousel` sharp, even at a worst-case size on 3x-density expanded tablet layouts (~384dp wide).
- **`THUMB_TARGET_PX = 256`** remains unchanged for reader page-grid thumbnails (`PageSelector`) to avoid increased disk usage and decode pressure during reader fast-scrolling.

### 2. Cover Integration (`CoverThumbnailExtractor.kt`)
Updated `CoverThumbnailExtractor.extractTo` to explicitly request `COVER_THUMB_TARGET_PX` during cover extraction:
```kotlin
return downscaleToJpeg(pageFile, destFile, targetPx = COVER_THUMB_TARGET_PX)
```
Other extraction paths (like PDF and page thumbnails) continue to use the default/provided resolutions appropriately.

### 3. On-Disk Cache Invalidation (`DatabaseModule.kt`)
Because `LibraryScanWorker` skips cover extraction if a thumbnail file already exists, changing the resolution constant would not affect already scanned items.
To invalidate existing low-res covers without requiring database migration or complex flag tracking:
- In `DatabaseModule.provideThumbnailsDir`, the cover thumbnail directory is migrated from `"thumbs"` to `"thumbs2"`.
- If a legacy `"thumbs"` directory exists on app startup, it is recursively deleted to reclaim space.
- New covers are extracted into `"thumbs2"` when a user initiates a library rescan.

## Verification

- **Code Integrity**: Code compiles and resolves the constants correctly.
- **Cache Migration**: Legacy `"thumbs"` is deleted, and `"thumbs2"` is created.
- **Manual Flow**: Next rescan forces low-res covers to be regenerated as 960px sharp images.
