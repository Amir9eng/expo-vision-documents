# Changelog

## 0.2.0

- **Android support**, with ML Kit on-device: text and paragraphs in reading order, barcodes, and detected data (addresses, dates, money, phone numbers, emails, links, flight and tracking numbers, card numbers and IBANs). Same API and error codes as iOS.
- On Android, `tables` and `lists` are empty, `title` is `null` and the whole image is one document. `customWords` and `useLanguageCorrection` are iOS only. See the README's Android section.
- `content://` URIs are accepted on Android.

## 0.1.2

- Fix the error code for an invalid `uri`: it was `ERR_INVALID_IMAGE_UR_I`, and is now `ERR_INVALID_IMAGE_URI` as documented.

## 0.1.1

- README: add screenshots of a document being read. No code changes.

## 0.1.0

First release.

- `recognizeDocument`, `recognizeDocuments`, `isAvailable`.
- Title, paragraphs, tables (grid + cells with spans), lists, barcodes and detected data (money, dates, phones, emails, links, addresses, measurements, flight, tracking and payment identifiers), each with a normalized top-left `box`.
- Options: `languages`, `customWords`, `useLanguageCorrection`, `detectBarcodes`.
- Error codes: `ERR_UNSUPPORTED_OS`, `ERR_INVALID_IMAGE_URI`, `ERR_IMAGE_NOT_FOUND`, `ERR_RECOGNITION_FAILED`, `ERR_UNAVAILABLE`.
