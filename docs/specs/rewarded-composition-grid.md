# Rewarded composition grid

**Status: Existing behavior.**

In ad-enabled Android builds, opening **Grid** preloads an official Google rewarded test ad when the existing UMP integration allows ad requests. The user can choose to watch the ad once it is ready. The app unlocks and selects the 3 × 3 rule-of-thirds overlay when the SDK grants the reward. The user can turn the overlay off or select it again for the rest of the current activity session, including after a rotation.

- The overlay sits inside the camera preview bounds and leaves tap-to-focus and saved JPEGs unchanged.
- Leaving the menu or closing an ad early leaves photo capture available. Only the reward callback grants access.
- Keep at most one loaded ad in memory. Discard it at 55 minutes or when advertising permission is revoked. Remove a fresh object from the cache before showing it.
- If loading or showing fails, let the user retry from the grid menu. In the default build, the grid is freely available. [Test advertising configuration](photo-gallery.md#test-advertising)
- The common UI owns the picker and rendering. The Android app supplies grid access and actions and handles the Google SDK and its lifecycle. Other platforms can supply their own options without depending on Android ads.

[Google's Android Rewarded Ads guide](https://developers.google.com/admob/android/rewarded)

## Debug profiling

- In **Grid**, tap **Debug mode** to switch between **Preload** and **On tap**. **Reset ad trial** clears the reward and memory cache while keeping the initialized SDK and UMP choices.
- Both modes accept the same watch action while a load is pending. Closing the menu cancels a requested show.
- Filter Logcat by `RewardedTiming` for the mode, trial number, cache hit, and timings based on the monotonic clock. Use Android Studio's **System Trace** to see the **Rewarded SDK load** and **Rewarded tap to shown** spans on Android 10 and newer.
- Compare both modes on the same phone and connection. Reset the trial, reopen Grid, and keep the time between opening the menu and pressing Watch similar between runs. Use the median of successful attempts and count failures separately.

## Acceptance criteria

| ID | Scenario | Expected behavior | Verification |
| --- | --- | --- | --- |
| GRID-01 | Default build | The grid is free and works without an ad request. | Phone |
| GRID-02 | Preload with permission | Cache at most one ad. Remove it before showing and discard it at 55 minutes or on permission loss. | Cache tests and controlled SDK callbacks |
| GRID-03 | Watch, cancel or retry | Only a reward unlocks the grid. Early close leaves capture usable. A failed load or show allows retry. Closing the menu cancels a pending show. | Test ads |
| GRID-04 | Rotate after a reward | The selection can be toggled for the activity session across rotation. | Phone |
| GRID-05 | Enable the overlay | Lines stay inside the preview, gestures still work and saved JPEGs contain no overlay. | Phone and saved file |

## Device verification

Compare the default build with an ad-enabled test build. Exercise both loading modes, close the menu while loading, then try cancellation, successful reward, rotation and a new activity session.

See the [coverage audit](../TEST_COVERAGE.md) for existing tests and remaining checks.
