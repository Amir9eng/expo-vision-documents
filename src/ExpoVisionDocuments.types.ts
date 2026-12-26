/** Normalized rectangle (0 to 1) with a top-left origin. Multiply by the image's width/height to get pixels. */
export type Box = { x: number; y: number; width: number; height: number };

export type TextBlock = { text: string; box: Box };

export type TableCell = {
  text: string;
  /** Zero-based row of the cell's top-left corner. */
  row: number;
  /** Zero-based column of the cell's top-left corner. */
  column: number;
  rowSpan: number;
  columnSpan: number;
};

export type Table = {
  /** Plain grid: `rows[r][c]` is the cell text. Merged cells repeat their text in each position they cover. */
  rows: string[][];
  /** Every cell once, with its position and span. */
  cells: TableCell[];
  box: Box;
};

export type ListMarkerType =
  | 'bullet'
  | 'hyphen'
  | 'lowercaseLatin'
  | 'uppercaseLatin'
  | 'decimal'
  | 'decorativeDecimal'
  | 'compositeDecimal'
  | 'other';

export type ListItem = {
  text: string;
  /** The marker as printed, e.g. `"•"` or `"2."`. */
  marker: string;
  markerType: ListMarkerType | null;
};

export type List = { items: ListItem[]; box: Box };

export type Barcode = {
  payload: string | null;
  /** e.g. `"qr"`, `"ean13"`, `"code128"`. */
  symbology: string;
  box: Box;
};

type DetectedBase = {
  /** The matched text, or `null` when Apple doesn't report where in the text the match is. */
  text: string | null;
  box: Box;
};

/**
 * Structured data found in the text (Apple DataDetection on iOS, ML Kit Entity Extraction on Android).
 * Switch on `type` to get the right fields. Android has no `measurement`; its addresses come with only `fullAddress`.
 */
export type DetectedData = DetectedBase &
  (
    | { type: 'link'; url: string }
    | { type: 'emailAddress'; email: string; label: string | null }
    | { type: 'phoneNumber'; phoneNumber: string; label: string | null }
    | {
        type: 'postalAddress';
        fullAddress: string;
        street: string | null;
        city: string | null;
        state: string | null;
        postalCode: string | null;
        country: string | null;
        label: string | null;
      }
    | {
        type: 'calendarEvent';
        allDay: boolean;
        /** ms since epoch */
        startDate: number | null;
        /** ms since epoch */
        endDate: number | null;
      }
    | {
        type: 'moneyAmount';
        amount: number;
        /** ISO 4217, e.g. `"USD"`, `"NGN"`. */
        currency: string;
      }
    | { type: 'measurement'; value: number }
    | { type: 'flightNumber'; airlineCode: string; flightNumber: string }
    | { type: 'shipmentTrackingNumber'; carrier: string; trackingNumber: string; url: string | null }
    | { type: 'paymentIdentifier'; identifier: string }
    | { type: 'unknown' }
  );

export type DetectedDataType = DetectedData['type'];

export type RecognizedDocument = {
  /** All the text, in reading order. */
  text: string;
  /** The document's title, if Vision found one. Always `null` on Android. */
  title: string | null;
  /** Blocks of text in reading order. Table cells are included too. */
  paragraphs: TextBlock[];
  /** Always empty on Android: ML Kit doesn't detect tables. */
  tables: Table[];
  /** Always empty on Android: ML Kit doesn't detect lists. */
  lists: List[];
  /** Links, emails, phone numbers, addresses, dates, money amounts and more. */
  detectedData: DetectedData[];
  barcodes: Barcode[];
  box: Box;
};

export type RecognizeOptions = {
  /**
   * BCP-47 languages, e.g. `['en-US', 'fr-FR']`. Default: detect automatically.
   * On Android the text reader handles Latin scripts, and the first supported language here is used for detected data.
   */
  languages?: string[];
  /** Words to prefer, like product or company names. iOS only. */
  customWords?: string[];
  /** Default `true`. Turn off for codes, serial numbers and other non-words. iOS only. */
  useLanguageCorrection?: boolean;
  /** Default `true`. */
  detectBarcodes?: boolean;
};

export type VisionDocumentsErrorCode =
  | 'ERR_UNSUPPORTED_OS'
  | 'ERR_INVALID_IMAGE_URI'
  | 'ERR_IMAGE_NOT_FOUND'
  | 'ERR_RECOGNITION_FAILED'
  | 'ERR_UNAVAILABLE';
