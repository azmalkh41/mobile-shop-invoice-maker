# Shop Invoice

Offline-first invoice app for a mobile phone shop, built with Kotlin and Jetpack Compose.
Create professional bills, keep every record on the device, print through Android's
print framework, or export a print-ready PDF.

- **Package:** `com.mobileshop.invoice`
- **Min Android:** 8.0 (API 26)
- **Target/compile SDK:** 35
- **Debug APK:** `app/build/outputs/apk/debug/app-debug.apk`

---

## What it does

### Dashboard
- Shop name from settings.
- Total invoices, invoices created today, total sales, pending balance and pending invoice count.
- Prominent **Create new invoice** action.
- Four most recent invoices with payment status.
- Quick access to invoice history and shop settings.

All figures are calculated from the local Room database.

### Shop settings
- Shop name (required), address, mobile, alternate mobile.
- Invoice prefix (default `INV`), authorised signature name, terms.
- **UPI ID** (optional) used for the payment QR printed on invoices. Type it
  manually, paste a UPI link, or tap **Scan QR code** to read a UPI payment QR
  with the phone's camera app. Scanning stays offline (ZXing core) and the app
  declares no camera permission.
- Default paper layout for new previews.
- Local JSON backup and restore through Android's document picker.
- Shop details are **snapshotted onto every invoice**. Later changes to shop
  settings never alter an already-issued invoice.

### Create / edit invoice
- Customer name, mobile and optional address.
- Any number of products; each product records brand, model, RAM, storage,
  colour, IMEI 1, optional IMEI 2, quantity, unit price and optional discount.
- Add-another-item flow in a bottom sheet, with inline validation.
- Duplicate IMEI detection across active invoices. A clearly-worded warning
  requires confirmation before saving; duplicate IMEIs inside one invoice are
  blocked outright.
- Full or partial payment. Summary shows subtotal, total discount, grand total,
  amount paid and balance due.
- `Grand total = subtotal − total discount`
- `Balance due = grand total − amount paid`
- Amount paid defaults to the full total until the user edits it, with
  **Full amount** / **No payment** shortcut buttons.
- Customer mobile, IMEI and price validation. No negative amounts; paid amount
  cannot exceed the grand total. Currency is stored as integer paise and parsed
  with `BigDecimal`.
- Editing locks the invoice number and invoice date while preserving the
  original shop snapshot and creation time.

### Invoice numbering
- Sequential, zero-padded three-digit suffix: `INV001`, `INV002`, …
- A single Room sequence table is used and numbering happens inside a database
  transaction, so numbers are not duplicated even if the prefix changes.
- The sequence is persisted and never reset when the app restarts.
- Existing invoices keep their number and prefix when viewed or edited.
- Deleting the newest invoice does not rewind the sequence; new invoices always
  move forward.

### Invoice preview and PDF
- The actual generated PDF is rendered into the preview with `PdfRenderer`, so
  the preview matches print/export output exactly.
- **A4 · Teal 2 copies** — default. Up to 4 items print on one A4 sheet with
  the customer copy on top, the shop copy underneath and a dashed "CUT HERE"
  guide between them. Invoices with 5–20 items print on two A4 pages (page 1
  customer copy, page 2 shop copy). More than 20 items asks you to switch to
  A5 single.
- **Teal A4 design**: teal top accent bar, uppercase shop name and contact
  line, teal "INVOICE" title, soft teal billed-to card with a PAID / PARTIAL /
  UNPAID pill, fixed-column item table (product, RAM / storage, colour,
  IMEI 1, IMEI 2, qty, rate, amount), a teal GRAND TOTAL band, terms on the
  left, UPI QR with payee details, right-aligned signature block, and a teal
  "Thank you for shopping with us! Visit again" footer.
- **A5 single** — one full-detail invoice per A5 page; automatically paginates
  long invoices with a repeated table header, kept-together summary, terms and
  signature block, and page numbering. Uses the navy + gold single-copy design
  with vector ✓ and ✂ marks.
- **Bundled static fonts** (`assets/fonts`: Noto Sans Regular/Bold, Noto Serif
  Bold for A5; DejaVu Sans Regular/Bold for the teal A4 sheet). No variable or
  system fonts are used, so word spacing, the ₹ symbol and text metrics stay
  stable in the generated PDF.
- **UPI payment QR** is generated entirely on the device from the saved UPI ID:
  `upi://pay?pa=…&pn=…&cu=INR`, with `&am=<balance due>` added when a balance is
  pending. The A5 layout shows a placeholder when no UPI ID is saved; the teal
  A4 layout hides the QR block when no UPI ID is saved.
- Thin print-friendly table borders and black/grey typography; no colour is
  required to read the document.
- **Print** opens Android's print dialog so the installed print service can
  offer printer, copies and paper selection.
- **Export PDF** uses the system document picker.
- **Share** sends the generated PDF through any installed share target.

### History
- Search by invoice number, customer name, customer mobile or IMEI.
- Date filters: all time, today, last 7 days, this month, or a custom range.
- Payment filters: all, paid, partial, unpaid.
- Filtered totals for sales, amount received, pending balance and item count.
- Results grouped by invoice date, newest first.
- Open details, reprint/export, or safely edit while keeping the invoice number.

### Invoice details
- Full customer and product information, including both IMEIs.
- Payment summary and derived status: **Paid**, **Partial** or **Unpaid**.
- Original shop snapshot, creation/update timestamps and invoice sequence.
- Preview/print, edit, and delete with an explicit confirmation dialog.

### Data and privacy
- 100% offline. There is **no INTERNET permission**, no account, no cloud
  service, no ads and no analytics. There is no camera permission either: QR
  scanning hands photo capture to the system camera app and decodes the image
  locally.
- Room database (`mobile_shop_invoice.db`) stores shop profile, invoices, items
  and the invoice sequence.
- DataStore stores only UI preferences (default layout, last backup time).
- `android:allowBackup="false"` keeps app data out of Android cloud backup.
- Backup files are plain JSON written to a location chosen by the user through
  the Storage Access Framework. They contain shop details, invoices and items.
- Hard delete after confirmation; related items are removed by foreign-key
  cascade.

---

## Project structure

```
app/src/main/java/com/mobileshop/invoice/
├── MainActivity.kt
├── InvoiceApplication.kt          # application + simple dependency container
├── data/
│   ├── BackupRepository.kt        # JSON backup, validation, replace/merge restore
│   └── PreferencesRepository.kt   # DataStore preferences
├── database/
│   ├── AppDatabase.kt             # Room database
│   ├── Daos.kt                    # shop, invoice, sequence queries
│   ├── Entities.kt                # ShopProfile, Invoice, InvoiceItem, sequence
│   └── Mappers.kt                 # entity ↔ domain mapping
├── models/
│   ├── Money.kt                   # paise arithmetic + Indian formatting
│   ├── Invoice.kt                 # domain models, totals, layout, status
│   └── Validators.kt              # mobile, IMEI, prefix validation
├── repository/
│   ├── InvoiceRepository.kt       # transactional numbering and invoice CRUD
│   └── ShopRepository.kt
├── pdf/
│   ├── InvoicePdfGenerator.kt     # A5 pagination / teal A4 generator
│   ├── TealInvoicePdf.kt          # teal A4 two-up / two-page design
│   ├── TealInvoiceMapper.kt       # Invoice -> TealInvoice mapping
│   ├── InvoicePageRenderer.kt     # A5 navy + gold measured canvas layout
│   ├── PdfTypefaces.kt            # bundled static font loading
│   ├── QrCodeRenderer.kt          # vector UPI QR renderer
│   └── PdfText.kt                 # text wrapping helpers
├── printing/
│   ├── InvoicePrintAdapter.kt     # streams PDF into Android print spooler
│   └── PdfActions.kt              # print, share, export
├── ui/
│   ├── components/                # design system, fields, dialogs, status chips
│   ├── navigation/AppNavHost.kt   # routes and screen wiring
│   ├── screens/                   # dashboard, editor, preview, history, detail, settings
│   ├── theme/                     # warm white/green Material 3 theme
│   └── AppState.kt
└── utils/DateUtils.kt             # local dates, day boundaries, formatting
```

Architecture: single-activity Compose app with MVVM. ViewModels expose
`StateFlow` state; repositories wrap Room and file operations; PDF generation and
backup work run off the main thread. No online API or remote dependency is used
at runtime.

---

## Build

### Requirements
- JDK 17
- Android SDK with platform 35 and build-tools
- Internet access for the first Gradle dependency download

`local.properties` must point at the local SDK:

```properties
sdk.dir=/home/ubuntu/Android/Sdk
```

### Debug APK

```bash
cd /home/ubuntu/invoice

JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
PATH=/usr/lib/jvm/java-17-openjdk-amd64/bin:$PATH \
ANDROID_HOME=$HOME/Android/Sdk \
./gradlew :app:assembleDebug --no-daemon
```

Output:

```
app/build/outputs/apk/debug/app-debug.apk
```

The debug build uses application id `com.mobileshop.invoice.debug` and is signed
with the standard debug key, so it can be installed directly for testing.
`applicationIdSuffix` is only applied to debug builds; a release build uses
`com.mobileshop.invoice`.

### Unit tests

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

The test suite covers money parsing/formatting, mobile/IMEI/prefix validation,
invoice arithmetic, payment status, shop snapshots, UPI ID validation and the
exact UPI payment URI, plus Robolectric rendering of the A5, teal A4 two-up,
teal A4 full-page and multi-page invoices (sample PNGs are written to
`app/build/reports/invoice-samples/`).

### Instrumented tests (emulator or device)

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w \
  -e class com.mobileshop.invoice.InvoiceFlowInstrumentedTest \
  com.mobileshop.invoice.debug.test/androidx.test.runner.AndroidJUnitRunner
```

This runs against an in-memory Room database and covers sequential numbering
across restarts of the repository, edit-preserving invoice number/date/shop
snapshot, normalized phone search, A5 PDF pagination, and the teal A4 PDF with
both copies rendered. It is intentionally separate from the JVM unit tests
because PDF rendering needs Android graphics.

### Install on a connected device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Printing notes and unavoidable limitations

1. **A print service is required.** Android does not expose raw USB/Wi-Fi
   printer sockets to normal apps. Printing uses the system print dialog, which
   needs a vendor print plugin (for example HP Print Service, Canon PRINT
   Business, Epson Print Enabler, Brother iPrint&Scan) or a network print
   service installed on the phone. The app cannot bypass that dialog or talk to
   a printer directly.
2. **Wi-Fi discovery is controlled by the print service.** Keep the phone and
   printer on the same network. Some printers only support USB, Bluetooth or a
   vendor cloud path; those require the vendor's own app/service.
3. **A5 support varies.** The A5 PDF is correctly sized (420 × 595 pt). Some
   print services only offer A4/Letter; use the print dialog's fit-to-page
   option, or choose the default teal A4 layout. The teal sheet is A4
   (595 × 842 pt) and works on ordinary A4 printers; cut along the dashed
   line.
4. **Copies and paper are chosen in the Android print dialog.** The app submits
   the PDF and preferred media size, but the print service owns the final copy
   count and tray selection.
5. **No printer installed?** Use **Export PDF**. The file can be saved to local
   storage, shared through another app, or printed later.
6. The app never needs the INTERNET permission. The installed print service
   handles local network communication.

---

## Backup format

Backups are UTF-8 JSON with this envelope:

```json
{
  "format": "mobile-shop-invoice-backup",
  "version": 2,
  "appVersion": "1.1.0-debug",
  "exportedAt": 1730000000000,
  "sequenceLastNumber": 1,
  "shop": {
    "shopName": "Sharma Mobile World",
    "address": "Main Road",
    "mobile": "9876543210",
    "altMobile": "",
    "invoicePrefix": "INV",
    "signatureName": "R. Sharma",
    "terms": "…",
    "upiId": "sharmamobile@okhdfcbank",
    "updatedAt": 1730000000000
  },
  "invoices": [
    {
      "invoiceNumber": "INV001",
      "sequenceNumber": 1,
      "invoicePrefix": "INV",
      "invoiceDate": 1730000000000,
      "createdAt": 1730000000000,
      "updatedAt": 1730000000000,
      "editCount": 0,
      "customerName": "Rahul Sharma",
      "customerMobile": "9876543210",
      "customerAddress": "",
      "subtotalPaise": 5000000,
      "discountPaise": 0,
      "grandTotalPaise": 5000000,
      "paidPaise": 5000000,
      "balancePaise": 0,
      "totalQuantity": 1,
      "shopSnapshot": { "…": "…" },
      "items": [ { "…": "…" } ]
    }
  ]
}
```

Restore validates the format, money totals, payment values, item quantities,
prices and duplicate invoice numbers before touching existing data:

- **Replace** — replaces local shop and invoices with the backup. The invoice
  sequence is advanced so future numbers cannot collide.
- **Merge** — keeps local data and adds only invoice numbers that do not already
  exist. Existing invoices are skipped.

Restoring a backup does not require any network connection. Keep backup files
somewhere safe; uninstalling the app removes the local database.

---

## Design

- Premium navy + gold identity on warm paper neutrals: navy header bands,
  gold accents, soft cards, restrained status colours.
- Serif display type for the shop identity and headline figures; system
  sans-serif for everything else (no font download needed).
- Material 3 components, rounded cards, generous spacing.
- One-handed primary actions at the bottom of the screen.
- Explicit loading, empty, error and success states.
- Light theme only, so printed and on-screen colour expectations stay
  predictable.

---

## Verification performed

- `:app:compileDebugKotlin` succeeds.
- `:app:testDebugUnitTest` — all 40 unit tests pass, including Robolectric
  rendering of the A5, teal A4 two-up / full-page and multi-page invoices, the
  paise-to-teal mapper, a QR round-trip check of the generated UPI payment URI,
  and QR image decoding + UPI ID extraction for the settings scanner.
- `:app:lintDebug` reports no errors.
- `:app:assembleDebug` produces a signed debug APK.
- Packaged manifest contains no `INTERNET` permission and declares
  `android.software.print` as optional.
- APK signature verified with APK Signature Scheme v2.
- Room schema v2 exported; the 1 → 2 migration adds `upiId` to the shop
  profile and `shop_upiId` to invoices with `DEFAULT ''`, preserving all
  existing rows.

Runtime emulator verification depends on the host. This build was compiled and
unit-tested on a Linux host; an x86_64 AVD without KVM can be extremely slow, so
install the APK on a physical Android device for the intended experience.
