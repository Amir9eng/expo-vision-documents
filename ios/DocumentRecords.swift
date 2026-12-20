import CoreGraphics
import DataDetection
import ExpoModulesCore
import Foundation
import Vision

// Records become plain JS objects (one @Field = one property). See expo-apple-weatherkit/HOW_IT_WORKS.md.
// Boxes are normalized (0…1) with a TOP-LEFT origin, like React Native layout. Vision uses bottom-left, so we flip.

struct BoxRecord: Record {
  @Field var x: Double = 0
  @Field var y: Double = 0
  @Field var width: Double = 0
  @Field var height: Double = 0

  init() {}

  init(_ rect: CGRect) {
    x = rect.minX
    y = 1 - rect.maxY  // flip: Vision's y grows upwards, React Native's grows downwards
    width = rect.width
    height = rect.height
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension BoxRecord {
  // Every Vision document part has a `boundingRegion` (a contour). Its path's bounding box is the rectangle we want.
  init(_ region: NormalizedRegion) {
    self.init(region.normalizedPath.boundingBox)
  }
}

struct TextBlockRecord: Record {
  @Field var text: String = ""
  @Field var box = BoxRecord()

  init() {}
}

struct TableCellRecord: Record {
  @Field var text: String = ""
  @Field var row: Int = 0
  @Field var column: Int = 0
  @Field var rowSpan: Int = 1
  @Field var columnSpan: Int = 1

  init() {}
}

struct TableRecord: Record {
  /// rows[r][c] = text. Merged cells repeat their text in every position they cover.
  @Field var rows: [[String]] = []
  @Field var cells: [TableCellRecord] = []
  @Field var box = BoxRecord()

  init() {}
}

struct ListItemRecord: Record {
  @Field var text: String = ""
  @Field var marker: String = ""       // the marker as printed, e.g. "•" or "2."
  @Field var markerType: String? = nil // "bullet", "hyphen", "decimal", … or null

  init() {}
}

struct ListRecord: Record {
  @Field var items: [ListItemRecord] = []
  @Field var box = BoxRecord()

  init() {}
}

struct BarcodeRecord: Record {
  @Field var payload: String? = nil
  @Field var symbology: String = ""
  @Field var box = BoxRecord()

  init() {}
}

// One flat Record for every kind of detected data. `type` says which fields are filled; the rest are null.
// (Swift enums with associated values can't cross the bridge directly, so we flatten them. Dojo World 6.)
struct DetectedDataRecord: Record {
  @Field var type: String = ""
  @Field var text: String? = nil // the matched text, when Apple reports where it is
  @Field var box = BoxRecord()

  @Field var url: String? = nil
  @Field var email: String? = nil
  @Field var phoneNumber: String? = nil
  @Field var label: String? = nil
  @Field var fullAddress: String? = nil
  @Field var street: String? = nil
  @Field var city: String? = nil
  @Field var state: String? = nil
  @Field var postalCode: String? = nil
  @Field var country: String? = nil
  @Field var allDay: Bool? = nil
  @Field var startDate: Double? = nil
  @Field var endDate: Double? = nil
  @Field var amount: Double? = nil
  @Field var currency: String? = nil
  @Field var value: Double? = nil
  @Field var airlineCode: String? = nil
  @Field var flightNumber: String? = nil
  @Field var carrier: String? = nil
  @Field var trackingNumber: String? = nil
  @Field var identifier: String? = nil

  init() {}
}

struct DocumentRecord: Record {
  @Field var text: String = ""
  @Field var title: String? = nil
  @Field var paragraphs: [TextBlockRecord] = []
  @Field var tables: [TableRecord] = []
  @Field var lists: [ListRecord] = []
  @Field var detectedData: [DetectedDataRecord] = []
  @Field var barcodes: [BarcodeRecord] = []
  @Field var box = BoxRecord()

  init() {}
}

// MARK: - Converting Vision's types

@available(iOS 26.0, tvOS 26.0, *)
extension DocumentRecord {
  init(_ container: DocumentObservation.Container) {
    self.init()
    let text = container.text
    self.text = text.transcript
    title = container.title?.transcript
    paragraphs = container.paragraphs.map { TextBlockRecord($0) }
    tables = container.tables.map { TableRecord($0) }
    lists = container.lists.map { ListRecord($0) }
    detectedData = text.detectedData.map { DetectedDataRecord($0, in: text.transcript) }
    barcodes = container.barcodes.map { BarcodeRecord($0) }
    box = BoxRecord(container.boundingRegion)
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension TextBlockRecord {
  init(_ block: DocumentObservation.Container.Text) {
    self.init()
    text = block.transcript
    box = BoxRecord(block.boundingRegion)
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension TableRecord {
  init(_ table: DocumentObservation.Container.Table) {
    self.init()
    let all = table.rows.flatMap { $0 }
    cells = all.map { cell in
      var c = TableCellRecord()
      c.text = cell.content.text.transcript
      c.row = cell.rowRange.lowerBound
      c.column = cell.columnRange.lowerBound
      c.rowSpan = cell.rowRange.count
      c.columnSpan = cell.columnRange.count
      return c
    }
    // Build a plain grid: easy to use from JS (rows[1][3] → "$50.00").
    let rowCount = (all.map { $0.rowRange.upperBound }.max() ?? -1) + 1
    let columnCount = (all.map { $0.columnRange.upperBound }.max() ?? -1) + 1
    var grid = Array(repeating: Array(repeating: "", count: columnCount), count: rowCount)
    for cell in all {
      for r in cell.rowRange {
        for c in cell.columnRange { grid[r][c] = cell.content.text.transcript }
      }
    }
    rows = grid
    box = BoxRecord(table.boundingRegion)
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension ListRecord {
  init(_ list: DocumentObservation.Container.List) {
    self.init()
    items = list.items.map { item in
      var r = ListItemRecord()
      r.text = item.itemString
      r.marker = item.markerString.trimmingCharacters(in: .whitespaces)
      r.markerType = item.markerType.map(markerName)
      return r
    }
    box = BoxRecord(list.boundingRegion)
  }
}

@available(iOS 26.0, tvOS 26.0, *)
func markerName(_ marker: DocumentObservation.Container.List.Marker) -> String {
  switch marker {
  case .bullet: return "bullet"
  case .hyphen: return "hyphen"
  case .lowercaseLatin: return "lowercaseLatin"
  case .uppercaseLatin: return "uppercaseLatin"
  case .decimal: return "decimal"
  case .decorativeDecimal: return "decorativeDecimal"
  case .compositeDecimal: return "compositeDecimal"
  @unknown default: return "other"  // Apple may add markers in future iOS versions
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension BarcodeRecord {
  init(_ barcode: BarcodeObservation) {
    self.init()
    payload = barcode.payloadString
    symbology = String(describing: barcode.symbology)
    box = BoxRecord(barcode.boundingRegion)
  }
}

@available(iOS 26.0, tvOS 26.0, *)
extension DetectedDataRecord {
  init(_ found: DocumentObservation.Container.DataDetectorMatch, in transcript: String) {
    self.init()
    let match = found.match
    // Only slice the string when the range really fits it, so a bad range can never crash the app.
    if let range = match.range, range.lowerBound >= transcript.startIndex, range.upperBound <= transcript.endIndex {
      text = String(transcript[range])
    }
    box = BoxRecord(found.boundingRegion)

    // `switch` over an enum with associated values: `let x` pulls the value out. (Dojo World 6: Enum Island.)
    switch match.details {
    case .link(let link):
      type = "link"
      url = link.url.absoluteString
    case .emailAddress(let e):
      type = "emailAddress"
      email = e.emailAddress
      label = e.label
    case .phoneNumber(let p):
      type = "phoneNumber"
      phoneNumber = p.phoneNumber
      label = p.label
    case .postalAddress(let a):
      type = "postalAddress"
      fullAddress = a.fullAddress
      street = a.street
      city = a.city
      state = a.state
      postalCode = a.postalCode
      country = a.region
      label = a.label
    case .calendarEvent(let e):
      type = "calendarEvent"
      allDay = e.allDay
      startDate = e.startDate.map { $0.timeIntervalSince1970 * 1000 }
      endDate = e.endDate.map { $0.timeIntervalSince1970 * 1000 }
    case .moneyAmount(let m):
      type = "moneyAmount"
      amount = NSDecimalNumber(decimal: m.amount).doubleValue
      currency = m.currency.identifier.uppercased()
    case .measurement(let m):
      type = "measurement"
      value = m.value
    case .flightNumber(let f):
      type = "flightNumber"
      airlineCode = f.airlineCode
      flightNumber = String(f.flightNumber)
    case .shipmentTrackingNumber(let s):
      type = "shipmentTrackingNumber"
      carrier = s.carrier
      trackingNumber = s.trackingNumber
      url = s.trackingURL?.absoluteString
    case .paymentIdentifier(let p):
      type = "paymentIdentifier"
      identifier = p.identifier
    @unknown default:
      type = "unknown"
    }
  }
}
