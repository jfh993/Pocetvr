PocketVR

Android Cardboard-style VR launcher prototype for Tecno Pova 7 5G.

## Included in this first implementation
- Side-by-side stereo view for phone-in-Cardboard viewers.
- Head orientation from Android rotation-vector sensor.
- Installed-app launcher using Android package visibility.
- Rear-camera hand tracking using CameraX + MediaPipe Hand Landmarker.
- Pinch gesture toggles the virtual launcher panel.
- GitHub Actions builds a debug APK and uploads it as an artifact.

## Important limitations
This is a phone-based Cardboard prototype, not a standalone VR headset runtime. The rear camera only tracks hands visible in its field of view through the viewer's camera window. It cannot track hands behind or beside the phone.
Launching a third-party Android app switches away from the VR scene; Android does not let an ordinary app embed arbitrary third-party apps as live 3D windows. In-app browser/media panels and true multi-window support are later milestones.

## Build locally
Use Android Studio, JDK 17, and Android SDK 35. Open this repository in Android Studio and run the app configuration. The MediaPipe model is downloaded by a Gradle task before packaging.

## Build on GitHub
Open Actions, select Android CI, and run the workflow. It builds app-debug.apk and stores it as a downloadable workflow artifact.

## Device setup
1. Install the APK.
2. Allow camera permission for hand tracking.
3. Place the phone in the Cardboard viewer with its rear camera exposed.
4. Launch PocketVR and calibrate the viewer position.
5. Keep hands in front of the rear camera. Pinch thumb and index finger to toggle the launcher panel.

## Privacy
Camera frames are processed on-device by MediaPipe. This prototype does not upload camera frames.
