# How expo-vision-documents works

Same shape as expo-apple-weatherkit (read its `HOW_IT_WORKS.md` first). This file covers only what's **new** here.

```
example/App.tsx        recognizeDocument(uri)
src/index.ts           checks we're on iOS, passes { options } through
ios/ExpoVisionDocumentsModule.swift   validates the file, runs Apple's RecognizeDocumentsRequest
ios/DocumentRecords.swift             turns Vision's nested types into JS objects
ios/DocumentExceptions.swift          error codes
```

## 1. An API newer than the package: `#available`

The package installs on iOS 16.4+, but `RecognizeDocumentsRequest` only exists on iOS 26+.

```swift
Function("isAvailable") { () -> Bool in
  if #available(iOS 26.0, tvOS 26.0, *) { return true }
  return false
}

AsyncFunction("recognizeDocuments") { (uri: String, options: RecognizeOptions) async throws -> [DocumentRecord] in
  guard #available(iOS 26.0, tvOS 26.0, *) else { throw UnsupportedOSException() }
  ...
}
```

- `#available(...)` is a **runtime** check: "is the phone running iOS 26 or newer?"
- `@available(iOS 26.0, *)` (with `@`) is a **compile-time** label on a function or extension: "only call me from code that already checked".
  The compiler then forces every caller to be inside an `#available` check. That's why `recognize(url:options:)` and all the
  converters in `DocumentRecords.swift` carry `@available`.
- In JS terms: like `if (typeof newApi === 'function')`, but the compiler makes sure you never forget it.
- **Weak linking** (`s.weak_frameworks = 'DataDetection'` in the podspec): `DataDetection` doesn't exist before iOS 26.
  A normal link would crash the whole app at launch on older iOS. A weak link means "if it's missing, just treat it as absent".

## 2. A Record as an *argument*

```swift
struct RecognizeOptions: Record {
  @Field var languages: [String]? = nil
  @Field var customWords: [String] = []
  ...
}
AsyncFunction("recognizeDocuments") { (uri: String, options: RecognizeOptions) ... }
```

Records work in both directions. JS passes `{ customWords: ['Kano'] }` and Expo fills the struct, using the defaults for anything missing.
That's why the TS wrapper always passes `options = {}`.

## 3. Structs you change need `var`

```swift
var request = RecognizeDocumentsRequest()
request.textRecognitionOptions.customWords = options.customWords
```

`RecognizeDocumentsRequest` is a **struct** (a value, like a JS object that's copied on assignment). A `let` struct can't change at all,
not even a nested property. So: `var`. (Dojo World 5, "Copy or Share?")

## 4. Enums with associated values → one flat Record

Apple describes each detected item as an enum where every case carries different data:

```swift
switch match.details {
case .moneyAmount(let m):
  type = "moneyAmount"
  amount = NSDecimalNumber(decimal: m.amount).doubleValue
  currency = m.currency.identifier.uppercased()
case .phoneNumber(let p):
  type = "phoneNumber"
  phoneNumber = p.phoneNumber
...
@unknown default:
  type = "unknown"
}
```

- `case .moneyAmount(let m)` matches *and* unpacks the case's value into `m`. Like a TS discriminated union plus destructuring in one line.
- These enums can't cross the bridge as-is, so we flatten them into one `DetectedDataRecord` with a `type` string and optional fields.
  On the TS side, `DetectedData` is a real discriminated union again, so `switch (d.type)` narrows the fields.
- `@unknown default` handles cases Apple adds in **future** iOS versions. Without it, a new iOS could add a case your switch doesn't know.
  Apple's frameworks are "resilient" (library evolution), so Swift requires it.
- `Decimal` (exact money maths) has no JS equivalent, so we convert to `Double` via `NSDecimalNumber`.

## 5. Coordinates: bottom-left vs top-left

Vision measures from the **bottom-left** corner, with y going up (maths style). React Native measures from the **top-left**, with y going down.

```swift
init(_ rect: CGRect) {
  x = rect.minX
  y = 1 - rect.maxY   // flip
  width = rect.width
  height = rect.height
}
```

Everything is normalized (0 to 1), so `1 - maxY` flips it. The example app's red/blue/green outlines prove the flip is right.

## 6. Never crash on a bad index

```swift
if let range = match.range, range.lowerBound >= transcript.startIndex, range.upperBound <= transcript.endIndex {
  text = String(transcript[range])
}
```

Swift strings are indexed by `String.Index`, not integers (because one "character" can be several bytes or code points).
Slicing with an index that doesn't fit the string **crashes**. In JS, `str.slice(99, 200)` just returns `""`, but Swift traps.
So we check the range first. `if let a = x, condition, condition { }` combines unwrapping and checks; all must pass.

## 7. Building a grid: nested arrays

```swift
var grid = Array(repeating: Array(repeating: "", count: columnCount), count: rowCount)
for cell in all {
  for r in cell.rowRange {
    for c in cell.columnRange { grid[r][c] = cell.content.text.transcript }
  }
}
```

- `Array(repeating:count:)` is `Array.from({ length }, () => ...)`.
- `cell.rowRange` is a `ClosedRange<Int>` (`1...2`), and you can loop over it directly.

## Everyday commands

```bash
cd ~/Desktop/workspace/swiftio/expo-vision-documents && nvm use
npm run prepare                          # build TS
cd example && npx expo run:ios           # after Swift changes
maestro test .maestro/documents.yaml     # end-to-end test (Metro must be running)
```

Quick experiments without the app: Vision runs on macOS too. Put this in `probe.swift` and run `swift probe.swift image.png`:

```swift
import Foundation
import Vision
let docs = try await RecognizeDocumentsRequest().perform(on: URL(fileURLWithPath: CommandLine.arguments[1]))
print(docs.first?.document.text.transcript ?? "nothing")
```
