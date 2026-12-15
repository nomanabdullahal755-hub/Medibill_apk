## Bluetooth POS Printer (Thermal Receipt Printing)

MediBill supports integration with Bluetooth thermal POS printers for printing medicine bills and customer receipts directly from the Android application.

### Features
- Scan and discover nearby Bluetooth printers.
- Connect to paired Bluetooth POS printers.
- Save a preferred printer for future use.
- Print medicine bills directly from the receipt screen.
- ESC/POS command support for compatible thermal printers.
- Support for 58mm and 80mm thermal paper.
- Test printing and printer connection management.
- Connection status and error handling.
- Offline printing without requiring an internet connection.
- Retain PDF receipt generation as an alternative.

### Technical Implementation
- Programming language: Kotlin
- Platform: Android
- Bluetooth: Android Bluetooth APIs
- Printer protocol: ESC/POS (compatible printers)
- UI: Jetpack Compose
- Architecture: Separate printer manager and receipt formatting components.

### Printer Compatibility
Bluetooth Classic (SPP) ESC/POS-compatible printers are the initial target.

Bluetooth Low Energy (BLE) and proprietary printer protocols require separate compatibility checks and implementation.

### Permissions
Bluetooth permissions are requested when the printer functionality is used, according to the Android version and API requirements.

### Important
Actual printer compatibility depends on the manufacturer's Bluetooth protocol, ESC/POS support and paper width. Test with the intended physical printer before relying on receipt printing.
