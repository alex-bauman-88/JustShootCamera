# JustShootCamera Privacy Policy

**Effective date** — December 24, 2026

This Privacy Policy explains how the Android version of JustShootCamera handles information when you take and browse photos. It also explains how advertising works in versions with ads enabled. JustShootCamera does not require an account.

## Camera and photos

JustShootCamera uses your device’s camera to display a live preview and take photos when you press the shutter. The app processes images on your device and saves the resulting JPEG files to the `DCIM/JustShootCamera` album in Android’s shared media storage. JustShootCamera does not upload your camera preview or photos to the developer or send them to Google AdMob.

The in-app gallery reads photos from the JustShootCamera album. If you choose **Show older photos**, Android can grant the app access to the selected JustShootCamera folder so it can display photos from earlier installations. On Android 9 and earlier, the app may request storage permissions to save and read photos in the shared album.

## Photo location

**Save photo location** is off by default. If you turn it on using the pin icon on the camera screen, JustShootCamera asks Android for location access. The app can use either approximate or precise location, depending on the permission you grant. You can take photos without granting access.

With this setting on and permission granted, the app requests location updates only while the camera screen is in the foreground. When you take a photo, the app saves latitude and longitude in the JPEG’s EXIF metadata if it has a location reading no more than 60 seconds old. Otherwise, it saves the photo without a location tag. You can view saved coordinates in **Details** in the gallery.

If you share a photo with its metadata intact, the recipient can see the saved coordinates. Turning off **Save photo location** or revoking location access in Android settings stops future tagging. It does not remove coordinates from photos you already saved.

## Advertising and privacy choices

**Ads are disabled by default.** In the default version, you can use the composition grid without watching an ad.

Versions with ads enabled use the Google Mobile Ads SDK to request Google AdMob test ads. The gallery can display a banner. Opening **Grid** on the camera screen may preload a rewarded ad before you decide whether to watch it. Watching the ad can unlock the 3 × 3 composition grid for the current session. You can always take photos without watching an ad.

Test advertisements use Google’s advertising services. Depending on your device settings, privacy choices, and the SDK configuration, Google may receive your IP address, device or account-related identifiers such as the Android advertising ID, information about interactions with the app or ads, and diagnostic information. Google may use this information to deliver and measure ads, analyze performance, and prevent fraud. An IP address may be used to estimate your general location. Google states that data collected by the Mobile Ads SDK is encrypted in transit. [Google Mobile Ads SDK data disclosure](https://developers.google.com/admob/android/privacy/play-data-disclosure).

In versions with ads enabled, JustShootCamera uses Google’s User Messaging Platform (UMP) to check whether a privacy message is required and to present it when applicable. UMP stores your privacy choices so they can be used for later ad requests. When **Privacy options** appears in the gallery, you can use it to review or change your choices. JustShootCamera uses UMP’s status to decide whether it can request an ad. You can also manage your advertising ID through Android settings where available. [How Google uses information from apps that use its services](https://policies.google.com/technologies/partner-sites).

## Retention and deletion

Saved photos remain in your device’s shared media storage until you delete them. They may remain there after you uninstall JustShootCamera. You can delete them using your device’s gallery or file manager. You can manage the app’s permissions and clear its local app data through Android settings. Clearing app data does not delete photos saved in the shared album.

Google handles information received through its services under its own privacy and retention practices. [Google Privacy Policy](https://policies.google.com/privacy) and [Google’s data retention policy](https://policies.google.com/technologies/retention).

## Changes and contact

If the app’s data practices change, this page will be updated with a new effective date. For privacy questions or requests concerning JustShootCamera, email [alex.mercer.developer@gmail.com](mailto:alex.mercer.developer@gmail.com).