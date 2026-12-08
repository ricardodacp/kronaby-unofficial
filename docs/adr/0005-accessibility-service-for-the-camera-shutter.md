# 5. An accessibility service for the camera shutter

- Status: accepted
- Date: 2026-12-08 (records a decision made before 0.12)

## Context

The camera action should take a photo from the watch, like the official app's remote shutter. Android lets an app open the camera (`STILL_IMAGE_CAMERA`), but not press its shutter: Pixel Camera only shoots by itself when Google Assistant opens it, which it checks with `isVoiceInteractionRoot`. Taking the photo inside the app with the camera API would need a whole camera screen and would not match the phone's own camera quality and gallery.

## Decision

- The camera action always opens the phone's camera, through a notification when the app is in the background.
- An optional accessibility service, **Kronaby: photo from the watch** (`CameraShutter`), opens Pixel Camera, selects its 5-second timer and presses the shutter like a finger would.
- The service is limited to the Pixel Camera package (`res/xml/camera_shutter.xml`), only receives window state changes, and only acts when the camera action runs. Users turn it on themselves in Android's accessibility settings.

## Consequences

- The automatic shutter works only with Pixel Camera, and can break when Pixel Camera changes its view ids.
- Accessibility services are powerful, so the README lists it under Permissions and explains its limits. Distribution through Google Play would need an accessibility declaration for this use.
- Without the service, the action still opens the camera.
