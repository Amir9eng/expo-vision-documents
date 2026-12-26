# expo-vision-documents

Read documents **on-device** in Expo and React Native, with Apple's Vision framework on iOS 26+ and Google's ML Kit on Android: full text, title, paragraphs, **tables as rows and cells**, **lists**, barcodes, and **detected data**: money amounts with currency, dates, phone numbers, emails, links, addresses, flight and tracking numbers.

<p align="center">
  <img src="https://raw.githubusercontent.com/Amir9eng/expo-vision-documents/main/docs/overlay.png" alt="An invoice with the table, list and detected data outlined" width="360">
  <img src="https://raw.githubusercontent.com/Amir9eng/expo-vision-documents/main/docs/detected.png" alt="Detected address, dates, amounts, phone number, email and link" width="360">
  <br>
  <sub>A made-up invoice read by the example app: table in red, list in blue, detected data in green.</sub>
</p>

```ts
import { recognizeDocument } from 'expo-vision-documents';

const doc = await recognizeDocument(photo.uri);

doc.title;          // "Invoice INV-2041"
doc.tables[0].rows; // [["Item","Qty","Unit price","Amount"], ["Business cards","500","$0.10","$50.00"], …]
doc.detectedData;   // [{ type: "moneyAmount", amount: 170, currency: "USD", text: "$170.00", box }, …]
```

- **No cloud, no API key, no cost per scan.** Images never leave the device (Neural Engine on iOS, ML Kit on Android).
- **Structure, not just OCR:** tables keep their rows and columns, lists keep their markers.
- **Positions for everything:** each table, list, paragraph and detected item has a normalized `box`, ready for overlays.
- Fully typed. `detectedData` is a discriminated union: `switch (d.type)` gives you the right fields.

| Platform | Supported |
|---|---|
| iOS 26+ | ✅ |
| iOS 16.4–18 | Installs and builds. `isAvailable()` returns `false`, `recognizeDocuments` rejects with `ERR_UNSUPPORTED_OS` |
| Android 7.0+ (API 24) | ✅ Text, paragraphs, barcodes and detected data. No tables, lists or title: see [Android](#android) |
| Web | ❌ `isAvailable()` returns `false`, calls reject with `ERR_UNAVAILABLE` |

Needs a [development build](https://docs.expo.dev/develop/development-builds/introduction/); it doesn't work in Expo Go. No config plugin, entitlement or permission is needed for the module itself. (Your app still needs camera or photo-library permission to *get* the image, e.g. through `expo-image-picker`.)

## Installation

```bash
npx expo install expo-vision-documents
npx expo run:ios      # or: npx expo run:android
```

Bare React Native: install [`expo`](https://docs.expo.dev/bare/installing-expo-modules/) first, then `npx pod-install`.

## Usage

With [`expo-image-picker`](https://docs.expo.dev/versions/latest/sdk/imagepicker/):

```tsx
import * as ImagePicker from 'expo-image-picker';
import { isAvailable, recognizeDocument } from 'expo-vision-documents';

async function scanReceipt() {
  if (!isAvailable()) return alert('Needs iOS 26 or Android');

  const result = await ImagePicker.launchCameraAsync({ mediaTypes: ['images'], quality: 1 });
  if (result.canceled) return;

  const doc = await recognizeDocument(result.assets[0].uri);
  if (!doc) return alert('No document found');

  const amounts = doc.detectedData.filter((d) => d.type === 'moneyAmount');
  const total = Math.max(...amounts.map((d) => d.amount)); // naive: the biggest amount
  console.log(`Total: ${total}`);
}
```

### Tables

```ts
const [table] = doc.tables;
const [header, ...rows] = table.rows; // string[][]
const items = rows.map((r) => Object.fromEntries(header.map((h, i) => [h, r[i]])));
// [{ Item: "Business cards", Qty: "500", "Unit price": "$0.10", Amount: "$50.00" }, …]
```

Merged cells repeat their text in every position of `rows`. Use `table.cells` (with `row`, `column`, `rowSpan`, `columnSpan`) if you need the exact layout.

### Detected data

```ts
for (const d of doc.detectedData) {
  switch (d.type) {
    case 'moneyAmount':   console.log(d.amount, d.currency); break;          // 170, "USD"
    case 'calendarEvent': console.log(new Date(d.startDate!)); break;
    case 'phoneNumber':   console.log(d.phoneNumber); break;
    case 'emailAddress':  console.log(d.email); break;
    case 'link':          console.log(d.url); break;
    case 'postalAddress': console.log(d.fullAddress, d.city, d.postalCode); break;
  }
}
```

### Drawing boxes over the image

Boxes are normalized (0 to 1) with a **top-left** origin, so they map straight onto an `<Image>`:

```tsx
<View>
  <Image source={{ uri }} style={{ width: W, height: H }} />
  {doc.tables.map((t, i) => (
    <View
      key={i}
      style={{
        position: 'absolute',
        left: t.box.x * W, top: t.box.y * H,
        width: t.box.width * W, height: t.box.height * H,
        borderWidth: 2, borderColor: 'tomato',
      }}
    />
  ))}
</View>
```

## API

### `isAvailable(): boolean`

`true` on iOS 26 and newer and on Android. Synchronous.

### `recognizeDocument(uri, options?): Promise<RecognizedDocument | null>`

The first document in the image, or `null`. Most photos contain one document.

### `recognizeDocuments(uri, options?): Promise<RecognizedDocument[]>`

Every document found in the image. On Android the whole image counts as one document.

`uri` must be a **local file**: a `file://` URI or an absolute path (on Android a `content://` URI works too). That's what `expo-image-picker`, `expo-camera` and `expo-asset` (`localUri`) give you. EXIF orientation is handled for you.

#### `RecognizeOptions`

| Option | Type | Default | |
|---|---|---|---|
| `languages` | `string[]` | auto-detect | BCP-47, e.g. `['en-US', 'fr-FR']`. On Android: the language used for detected data |
| `customWords` | `string[]` | `[]` | Words to prefer, like product or company names. iOS only |
| `useLanguageCorrection` | `boolean` | `true` | Turn off for codes and serial numbers. iOS only |
| `detectBarcodes` | `boolean` | `true` | |

#### `RecognizedDocument`

| Field | Type | |
|---|---|---|
| `text` | `string` | All text, in reading order |
| `title` | `string \| null` | |
| `paragraphs` | `{ text, box }[]` | Text blocks in reading order. **Table cells are included too** |
| `tables` | `Table[]` | `{ rows: string[][], cells: TableCell[], box }` |
| `lists` | `List[]` | `{ items: { text, marker, markerType }[], box }`. `markerType`: `bullet`, `hyphen`, `decimal`, `lowercaseLatin`, … |
| `detectedData` | `DetectedData[]` | See below |
| `barcodes` | `{ payload, symbology, box }[]` | QR codes, EAN, Code 128, … |
| `box` | `Box` | `{ x, y, width, height }`, normalized, top-left origin |

#### `DetectedData`

Every item has `type`, `text` (the matched text, or `null` when Apple doesn't say where it is) and `box`. Plus:

| `type` | Fields |
|---|---|
| `moneyAmount` | `amount: number`, `currency: string` (ISO 4217, e.g. `"USD"`) |
| `calendarEvent` | `startDate`, `endDate` (ms since epoch, or `null`), `allDay` |
| `phoneNumber` | `phoneNumber`, `label` |
| `emailAddress` | `email`, `label` |
| `link` | `url` |
| `postalAddress` | `fullAddress`, `street`, `city`, `state`, `postalCode`, `country`, `label` |
| `measurement` | `value` |
| `flightNumber` | `airlineCode`, `flightNumber` |
| `shipmentTrackingNumber` | `carrier`, `trackingNumber`, `url` |
| `paymentIdentifier` | `identifier` |

### Errors

| `code` | When |
|---|---|
| `ERR_UNSUPPORTED_OS` | iOS older than 26 |
| `ERR_INVALID_IMAGE_URI` | `uri` isn't a `file://` URI or an absolute path |
| `ERR_IMAGE_NOT_FOUND` | No file at that path |
| `ERR_RECOGNITION_FAILED` | Vision or ML Kit couldn't process the image (corrupt or unsupported format). `message` has the reason |
| `ERR_UNAVAILABLE` | Web |

## Android

Android uses [ML Kit](https://developers.google.com/ml-kit), all on-device: Text Recognition v2, Barcode Scanning and Entity Extraction. The text and barcode models ship inside your app (a few MB); no Google Play services needed.

What's different from iOS:

- **No `tables`, `lists` or `title`.** ML Kit doesn't detect them, so they're always empty / `null`. Table cells still come back as `paragraphs`, in reading order (row by row).
- **One document per image.** `recognizeDocuments` returns at most one.
- **Detected data needs Android 8.0+** and downloads a ~5 MB language model the first time (then works offline). Without a connection on first use, or on Android 7.x, `detectedData` is empty and everything else still works. Addresses come back as `fullAddress` only; there's no `measurement` type; card numbers and IBANs come back as `paymentIdentifier`. A detected item's `box` covers the whole line it's on.
- **Latin scripts only** for now (English, French, Spanish, German, …).
- **Small text reads less accurately than on iOS.** In the sample invoice, ML Kit read the email as `billing @ kanoprint.example`, so it wasn't detected as an email.
- `customWords` and `useLanguageCorrection` are ignored.

## Good to know

These come from Apple's models, not this module:

- **Small amounts can be missed** as `moneyAmount` (in testing, `$0.10` wasn't detected, `$50.00` was). They're still in `text` and in table cells.
- **Wording changes dates:** "Due 30 January 2027" comes back as a range from *today* to 30 January.
- **`paragraphs` includes table cells.** Use `tables` for tabular data and filter paragraphs by box if you need prose only.
- **Photo quality matters:** flat, well-lit, in focus. For best results crop to the page first (for example with a document camera).
- **The Simulator works** (it runs on your Mac's hardware), so you can test without a device.

## Example app

[`example/`](https://github.com/Amir9eng/expo-vision-documents/tree/main/example) reads a bundled sample invoice, a photo from the library, or a camera shot, and draws boxes over tables (red), lists (blue) and detected data (green).

```bash
git clone https://github.com/Amir9eng/expo-vision-documents
cd expo-vision-documents && npm install && npm run prepare
cd example && npm install && npx expo run:ios   # or run:android
```

End-to-end test with [Maestro](https://maestro.dev): `cd example && maestro test .maestro/documents.yaml`.

## Roadmap

- Read straight from a camera frame (VisionCamera frame processor)
- PDFs (multi-page)
- Per-line and per-word boxes with confidence

## License

MIT
