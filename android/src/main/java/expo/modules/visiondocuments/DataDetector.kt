package expo.modules.visiondocuments

import android.os.Build
import com.google.mlkit.nl.entityextraction.DateTimeEntity
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityAnnotation
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import com.google.mlkit.nl.entityextraction.TrackingNumberEntity
import kotlinx.coroutines.tasks.await
import kotlin.math.pow

/** One match: where it is in the text, and its JS fields (`type`, `text` and the type's own fields). */
internal data class FoundData(val start: Int, val end: Int, val fields: Map<String, Any?>)

/**
 * ML Kit Entity Extraction → the same `DetectedData` shapes Apple's DataDetection gives on iOS.
 * Android has no "measurement" type; it adds IBANs and card numbers (as `paymentIdentifier`) and ISBNs (as `unknown`).
 */
internal object DataDetector {
  suspend fun detect(text: String, languages: List<String>?): List<FoundData> {
    // Entity extraction needs Android 8.0 (API 26). On 7.x we still return the text and barcodes.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
    // The first requested language ML Kit supports, else English.
    val language = languages?.firstNotNullOfOrNull { EntityExtractorOptions.fromLanguageTag(it) }
      ?: EntityExtractorOptions.ENGLISH
    return EntityExtraction.getClient(EntityExtractorOptions.Builder(language).build()).use { extractor ->
      extractor.downloadModelIfNeeded().await() // once per language (~5 MB), then it works offline
      val annotations = extractor.annotate(EntityExtractionParams.Builder(text).build()).await()
      annotations.flatMap { annotation -> annotation.entities.map { found(it, annotation) } }.sortedBy { it.start }
    }
  }

  private fun found(entity: Entity, annotation: EntityAnnotation): FoundData {
    val matched = annotation.annotatedText
    val fields: Map<String, Any?> =
      when (entity.type) {
        Entity.TYPE_URL -> mapOf("type" to "link", "url" to matched)
        Entity.TYPE_EMAIL -> mapOf("type" to "emailAddress", "email" to matched, "label" to null)
        Entity.TYPE_PHONE -> mapOf("type" to "phoneNumber", "phoneNumber" to matched, "label" to null)
        // ML Kit finds addresses but doesn't split them into parts.
        Entity.TYPE_ADDRESS ->
          mapOf(
            "type" to "postalAddress",
            "fullAddress" to matched,
            "street" to null,
            "city" to null,
            "state" to null,
            "postalCode" to null,
            "country" to null,
            "label" to null,
          )
        Entity.TYPE_DATE_TIME -> {
          val dateTime = entity.asDateTimeEntity()
          mapOf(
            "type" to "calendarEvent",
            // A date with no time of day reads as an all-day event, like iOS.
            "allDay" to (dateTime?.dateTimeGranularity in DAY_OR_COARSER),
            "startDate" to dateTime?.timestampMillis?.toDouble(),
            "endDate" to null,
          )
        }
        Entity.TYPE_MONEY -> {
          val money = entity.asMoneyEntity()
          mapOf(
            "type" to "moneyAmount",
            "amount" to money?.let { amount(it.integerPart, it.fractionalPart, matched) },
            "currency" to currencyCode(money?.unnormalizedCurrency ?: ""),
          )
        }
        Entity.TYPE_FLIGHT_NUMBER -> {
          val flight = entity.asFlightNumberEntity()
          mapOf("type" to "flightNumber", "airlineCode" to flight?.airlineCode, "flightNumber" to flight?.flightNumber)
        }
        Entity.TYPE_TRACKING_NUMBER -> {
          val tracking = entity.asTrackingNumberEntity()
          mapOf(
            "type" to "shipmentTrackingNumber",
            "carrier" to carrierName(tracking?.parcelCarrier),
            "trackingNumber" to tracking?.parcelTrackingNumber,
            "url" to null,
          )
        }
        Entity.TYPE_PAYMENT_CARD ->
          mapOf("type" to "paymentIdentifier", "identifier" to entity.asPaymentCardEntity()?.paymentCardNumber)
        Entity.TYPE_IBAN -> mapOf("type" to "paymentIdentifier", "identifier" to entity.asIbanEntity()?.iban)
        else -> mapOf("type" to "unknown")
      }
    return FoundData(annotation.start, annotation.end, fields + ("text" to matched))
  }

  private val DAY_OR_COARSER =
    setOf(
      DateTimeEntity.GRANULARITY_YEAR,
      DateTimeEntity.GRANULARITY_MONTH,
      DateTimeEntity.GRANULARITY_WEEK,
      DateTimeEntity.GRANULARITY_DAY,
    )

  /**
   * ML Kit gives the fraction as a whole number (12.05 → 5), so the digits after the separator in the
   * matched text tell us where the decimal point goes.
   */
  internal fun amount(integerPart: Int, fractionalPart: Int, matched: String): Double {
    if (fractionalPart == 0) return integerPart.toDouble()
    val digits = Regex("""[.,](\d+)\D*$""").find(matched)?.groupValues?.get(1)?.length
      ?: fractionalPart.toString().length
    return integerPart + fractionalPart / 10.0.pow(digits)
  }

  /** ML Kit returns the currency as printed ("$", "€", "NGN"); iOS returns ISO 4217 codes. */
  internal fun currencyCode(printed: String): String {
    val symbol = printed.trim()
    SYMBOLS[symbol]?.let { return it }
    return if (symbol.length == 3 && symbol.all { it.isLetter() }) symbol.uppercase() else symbol
  }

  private val SYMBOLS =
    mapOf(
      "$" to "USD", "US$" to "USD", "€" to "EUR", "£" to "GBP", "¥" to "JPY", "₦" to "NGN", "₹" to "INR",
      "₩" to "KRW", "₽" to "RUB", "₺" to "TRY", "₱" to "PHP", "R$" to "BRL", "₫" to "VND", "₪" to "ILS",
      "₵" to "GHS", "CHF" to "CHF", "C$" to "CAD", "A$" to "AUD",
    )

  private fun carrierName(carrier: Int?): String =
    when (carrier) {
      TrackingNumberEntity.CARRIER_FEDEX -> "FedEx"
      TrackingNumberEntity.CARRIER_UPS -> "UPS"
      TrackingNumberEntity.CARRIER_DHL -> "DHL"
      TrackingNumberEntity.CARRIER_USPS -> "USPS"
      TrackingNumberEntity.CARRIER_ONTRAC -> "OnTrac"
      TrackingNumberEntity.CARRIER_LASERSHIP -> "LaserShip"
      TrackingNumberEntity.CARRIER_ISRAEL_POST -> "Israel Post"
      TrackingNumberEntity.CARRIER_SWISS_POST -> "Swiss Post"
      TrackingNumberEntity.CARRIER_MSC -> "MSC"
      TrackingNumberEntity.CARRIER_AMAZON -> "Amazon"
      TrackingNumberEntity.CARRIER_I_PARCEL -> "i-parcel"
      else -> "unknown"
    }
}
