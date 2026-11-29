# Device compatibility testing

Pixel Island is being adapted for Android devices beyond the original Google Pixel development phone.

## Please report only tests you actually performed

For every test, include:
- Manufacturer and exact device model.
- Android version and manufacturer skin/version.
- Screen resolution and display size setting, if known.
- Front camera layout: centered punch-hole, corner punch-hole, notch, or no visible cutout.
- Whether Display over other apps permission is enabled.
- Whether the optional Pixel Island Accessibility service is enabled.
- App version and test date.

## Test checklist

- [ ] App installs and opens.
- [ ] Permission setup is understandable.
- [ ] Island appears near the front camera.
- [ ] Island does not cover important status icons more than expected.
- [ ] Touch works on the collapsed island.
- [ ] Expanded island opens and closes.
- [ ] Music information and controls work with a supported media app.
- [ ] Notification previews work after notification access is granted.
- [ ] Bluetooth connection events work.
- [ ] Charging animation and battery status work.
- [ ] Island survives screen off/on.
- [ ] Island recovers after app process restart or device reboot.
- [ ] No unusual battery drain during a 30-minute idle test.

## Current verification status

- Google Pixel 9a: primary development device; previous app builds were confirmed to run by the project owner.
- Samsung, Xiaomi/Redmi/POCO, Motorola, OnePlus, Nothing, Oppo/Realme and foldables: compatibility targets, not yet independently verified.

Do not mark a device as supported based only on successful compilation. A real-device test is required.
