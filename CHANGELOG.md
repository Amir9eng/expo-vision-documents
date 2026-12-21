# Changelog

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
